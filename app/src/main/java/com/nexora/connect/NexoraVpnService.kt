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
import com.nexora.connect.tunnel.TunnelConfig
import com.nexora.connect.tunnel.TunnelEngine

class NexoraVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null

    private val tunnelEngine: TunnelEngine = NativeCoreTunnelEngine { reason ->
        syncEngineStatusPrefs("Error de motor: $reason", connected = false)
        stopVpnSession()
    }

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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnSession()
                return START_NOT_STICKY
            }

            ACTION_START, null -> {
                currentSubUrl = intent?.getStringExtra("sub_url").orEmpty()
                currentServerId = intent?.getStringExtra("server_id").orEmpty()
                currentServerName = intent?.getStringExtra("server_name").orEmpty()
                currentServerHost = intent?.getStringExtra("server_host").orEmpty()
                currentServerPort = intent?.getIntExtra("server_port", 443) ?: 443
                currentProtocolMode = intent?.getStringExtra("protocol_mode").orEmpty()
                currentServerSni = intent?.getStringExtra("server_sni").orEmpty()
                currentServerPublicKey = intent?.getStringExtra("server_public_key").orEmpty()
                currentServerShortId = intent?.getStringExtra("server_short_id").orEmpty()
                currentServerPath = intent?.getStringExtra("server_path").orEmpty()

                startForeground(NOTIFICATION_ID, buildNotification())

                val statusMsg = if (CoreRuntimeBridge.isLibboxAvailable()) {
                    "Servicio VPN iniciado (core nativo listo)"
                } else {
                    "Servicio VPN iniciado (sin libbox.aar en app/libs)"
                }
                syncEngineStatusPrefs(statusMsg, connected = true)

                val config = TunnelConfig(
                    subUrl = currentSubUrl,
                    serverId = currentServerId,
                    serverName = currentServerName,
                    serverHost = currentServerHost,
                    serverPort = currentServerPort,
                    protocolMode = currentProtocolMode,
                    serverSni = currentServerSni,
                    serverPublicKey = currentServerPublicKey,
                    serverShortId = currentServerShortId,
                    serverPath = currentServerPath
                )

                val established = prepareTunnelInterface()
                if (!established) {
                    stopVpnSession()
                    return START_NOT_STICKY
                }

                vpnInterface?.let { fd ->
                    tunnelEngine.start(fd.detachFd(), config)
                }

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
                .setMtu(1400)

            vpnInterface = builder.establish()
            vpnInterface != null
        } catch (_: Exception) {
            false
        }
    }

    private fun syncEngineStatusPrefs(status: String, connected: Boolean) {
        getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_connected", connected)
            .putString("status_message", status)
            .apply()
    }

    private fun syncDisconnectedPrefs() {
        getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("is_connected", false)
            .putString("status_message", "Servicio VPN detenido")
            .apply()
    }

    private fun stopVpnSession() {
        try {
            tunnelEngine.stop()
        } catch (_: Exception) {
        }

        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        } finally {
            vpnInterface = null
        }

        syncDisconnectedPrefs()
        stopForeground(STOP_FOREGROUND_REMOVE)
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
                "${currentProtocolMode.ifBlank { "VPN" }} · $currentServerHost:$currentServerPort"
            currentSubUrl.isNotBlank() -> "Suscripcion activa"
            CoreRuntimeBridge.isLibboxAvailable() -> "Core nativo listo"
            else -> "VPN activa (sin libbox.aar en app/libs)"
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
            .setSmallIcon(android.R.drawable.ic_lock_lock)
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
        const val ACTION_START = "com.nexora.connect.ACTION_START"
        const val ACTION_STOP = "com.nexora.connect.ACTION_STOP"
        private const val CHANNEL_ID = "nexora_vpn_channel"
        private const val NOTIFICATION_ID = 1001
    }
}
