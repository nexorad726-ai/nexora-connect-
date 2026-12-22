package com.nexora.connect

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object NexoraVpnControls {
    const val ACTION_START = "com.nexora.connect.ACTION_START"
    const val ACTION_STOP = "com.nexora.connect.ACTION_STOP"

    const val EXTRA_SERVER_NAME = "extra_server_name"
    const val EXTRA_SERVER_HOST = "extra_server_host"
    const val EXTRA_SERVER_PORT = "extra_server_port"
    const val EXTRA_SERVER_SNI = "extra_server_sni"
    const val EXTRA_AUTH_TOKEN = "extra_auth_token"

    fun start(context: Context, config: VpnServerConfig = VpnConfigPrefs.read(context)) {
        val intent = Intent(context, NexoraVpnService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_SERVER_NAME, config.serverName)
            putExtra(EXTRA_SERVER_HOST, config.serverHost)
            putExtra(EXTRA_SERVER_PORT, config.serverPort)
            putExtra(EXTRA_SERVER_SNI, config.serverSni)
            putExtra(EXTRA_AUTH_TOKEN, config.authToken)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, NexoraVpnService::class.java).apply {
            action = ACTION_STOP
        }
        context.startService(intent)
    }
}
