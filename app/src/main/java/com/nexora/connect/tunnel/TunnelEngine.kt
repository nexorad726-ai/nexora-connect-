package com.nexora.connect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.nexora.connect.tunnel.CoreRuntimeBridge
import com.nexora.connect.tunnel.NativeCoreTunnelEngine
import com.nexora.connect.tunnel.NoOpTunnelEngine
import com.nexora.connect.tunnel.TunnelConfig
import com.nexora.connect.tunnel.TunnelEngine

class NexoraVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var activeEngine: TunnelEngine? = null

    private var currentSubUrl: String = ""
    private var currentServerId: String = ""
    private var currentServerName: String = ""
    private var currentServerHost: String = ""
    private var currentServerPort: Int = 443
    private var currentProtocolMode: String = ""
    private var currentServerSni: String = ""
    private var currentServerPublicKey: String = ""
    private var currentServerShortId: String = ""
    private var currentServerPath: String = ""
    private var currentAuthToken: String = ""

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnSession()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                currentSubUrl = intent?.getStringExtra(NexoraVpnControls.EXTRA_SUB_URL).orEmpty()
                currentServerId = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_ID).orEmpty()
                currentServerName = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_NAME).orEmpty()
                currentServerHost = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_HOST).orEmpty()
                currentServerPort = intent?.getIntExtra(NexoraVpnControls.EXTRA_SERVER_PORT, 443) ?: 443
                currentProtocolMode = intent?.getStringExtra(NexoraVpnControls.EXTRA_PROTOCOL_MODE).orEmpty()
                currentServerSni = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_SNI).orEmpty()
                currentServerPublicKey = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_PUBLIC_KEY).orEmpty()
                currentServerShortId = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_SHORT_ID).orEmpty()
                currentServerPath = intent?.getStringExtra(NexoraVpnControls.EXTRA_SERVER_PATH).orEmpty()
                currentAuthToken = intent?.getStringExtra(NexoraVpnControls.EXTRA_AUTH_TOKEN).orEmpty()

                startForeground(NOTIFICATION_ID, buildNotification())

                if (!prepareTunnelInterface()) {
                    syncPrefs(status = "Error al crear interfaz VPN", connected = false)
                    stopVpnSession()
                    return START_NOT_STICKY
                }

                val pfd = vpnInterface
                val tunFd = pfd?.detachFd() ?: -1
                // Al hacer detachFd(), el ParcelFileDescriptor original ya no es dueño del fd.
                vpnInterface = null

                if (tunFd <= 0) {
                    syncPrefs(status = "Descriptor TUN invalido", connected = false)
                    stopVpnSession()
                    return START_NOT_STICKY
                }

                val isDemo = currentServerHost.isBlank()
                val tunnelConfig = TunnelConfig(
                    subUrl = currentSubUrl,
                    serverId = currentServerId,
                    serverName = currentServerName,
                    serverHost = currentServerHost,
                    serverPort = currentServerPort,
                    protocolMode = currentProtocolMode,
                    serverSni = currentServerSni,
                    serverPublicKey = currentServerPublicKey,
                    serverShortId = currentServerShortId,
                    serverPath = currentServerPath,
                    authToken = currentAuthToken
                )

                var engineError: String? = null
                val engine: TunnelEngine = if (isDemo) {
                    NoOpTunnelEngine()
                } else {
                    NativeCoreTunnelEngine { reason ->
                        engineError = reason
                    }
                }

                activeEngine?.stop()
                activeEngine = engine
                engine.start(tunFd, tunnelConfig)

                if (!isDemo && !CoreRuntimeBridge.isLibboxAvailable()) {
                    engineError = engineError ?: "Core libbox no incluido en el APK"
                }

                if (engineError != null) {
                    syncPrefs(status = engineError!!, connected = false)
                    stopVpnSession(rawFd = tunFd)
                    return START_NOT_STICKY
                }

                val statusMsg = if (isDemo) {
                    "Modo Demo activo"
                } else {
                    "Servicio VPN activo"
                }
                syncPrefs(status = statusMsg, connected = true)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        stopVpnSession()
        super.onRevoke()
    }

    private fun prepareTunnelInterface(): Boolean {
        if (vpnInterface != null) return true
        return try {
            val builder = Builder()
                .setSession(currentServerName.ifBlank { "Nexora Connect" })
                .addAddress("10.66.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDnsServer("1.1.1.1")
                .setMtu(1400)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            vpnInterface = builder.establish()
            vpnInterface != null
        } catch (_: Exception) {
            false
        }
    }

    private fun syncPrefs(status: String, connected: Boolean) {
        getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_connected", connected)
            .putString("status_message", status)
            .apply()

        getSharedPreferences("nexora_ui_cache", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("vpn_active", connected)
            .putString("status_note", status)
            .apply()
    }

    private fun stopVpnSession(rawFd: Int = -1) {
        try {
            activeEngine?.stop()
        } catch (_: Exception) {
        } finally {
            activeEngine = null
        }

        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        } finally {
            vpnInterface = null
        }

        if (rawFd > 0) {
            try {
                ParcelFileDescriptor.adoptFd(rawFd).close()
            } catch (_: Exception) {
            }
        }

        syncPrefs(status = "VPN detenida", connected = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun buildNotification(): Notification {
        ensureNotificationChannel()

        val stopIntent = Intent(this, NexoraVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (currentServerName.isNotBlank()) {
            "Nexora Connect - $currentServerName"
        } else {
            "Nexora Connect"
        }

        val detail = when {
            currentServerHost.isNotBlank() ->
                "${currentProtocolMode.ifBlank { "VPN" }} -> $currentServerHost:$currentServerPort"
            currentSubUrl.isNotBlank() -> "Suscripcion activa"
            else -> "Modo Demo activo"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle(title)
            .setContentText(detail)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Desconectar",
                    stopPendingIntent
                ).build()
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nexora VPN",
                NotificationManager.IMPORTANCE_LOW
            )
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopVpnSession()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = NexoraVpnControls.ACTION_START
        const val ACTION_STOP = NexoraVpnControls.ACTION_STOP
        private const val CHANNEL_ID = "nexora_vpn_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
