package com.nexora.connect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor

class NexoraVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null

    private var currentSubUrl: String = ""
    private var currentServerId: String = ""
    private var currentServerName: String = ""
    private var currentServerHost: String = ""
    private var currentServerPort: Int = 443
    private var currentProtocolMode: String = ""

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

                startForeground(NOTIFICATION_ID, buildNotification())
                prepareTunnelInterface()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun prepareTunnelInterface() {
        if (vpnInterface != null) return

        val builder = Builder()
            .setSession(currentServerName.ifBlank { "Nexora Connect" })
            .addAddress("10.66.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .setMtu(1400)

        vpnInterface = builder.establish()
    }

    private fun stopVpnSession() {
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        } finally {
            vpnInterface = null
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {
        ensureNotificationChannel()

        val title = if (currentServerName.isNotBlank()) {
            "Nexora Connect · $currentServerName"
        } else {
            "Nexora Connect"
        }

        val detail = if (currentServerHost.isNotBlank()) {
            "${currentProtocolMode.ifBlank { "VPN" }} · $currentServerHost:$currentServerPort"
        } else if (currentSubUrl.isNotBlank()) {
            "Suscripción activa"
        } else {
            "Servicio iniciado (pendiente core)"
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
