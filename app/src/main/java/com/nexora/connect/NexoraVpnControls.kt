package com.nexora.connect

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object NexoraVpnControls {
    const val ACTION_START = "com.nexora.connect.ACTION_START"
    const val ACTION_STOP = "com.nexora.connect.ACTION_STOP"

    const val EXTRA_SUB_URL = "sub_url"
    const val EXTRA_SERVER_ID = "server_id"
    const val EXTRA_SERVER_NAME = "server_name"
    const val EXTRA_SERVER_HOST = "server_host"
    const val EXTRA_SERVER_PORT = "server_port"
    const val EXTRA_PROTOCOL_MODE = "protocol_mode"
    const val EXTRA_SERVER_SNI = "server_sni"
    const val EXTRA_SERVER_PUBLIC_KEY = "server_public_key"
    const val EXTRA_SERVER_SHORT_ID = "server_short_id"
    const val EXTRA_SERVER_PATH = "server_path"
    const val EXTRA_AUTH_TOKEN = "auth_token"

    fun start(context: Context, config: VpnServerConfig = VpnConfigPrefs.read(context)) {
        val intent = Intent(context, NexoraVpnService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_SUB_URL, config.subUrl)
            putExtra(EXTRA_SERVER_ID, config.serverId)
            putExtra(EXTRA_SERVER_NAME, config.serverName)
            putExtra(EXTRA_SERVER_HOST, config.serverHost)
            putExtra(EXTRA_SERVER_PORT, config.serverPort)
            putExtra(EXTRA_PROTOCOL_MODE, config.protocolMode)
            putExtra(EXTRA_SERVER_SNI, config.serverSni)
            putExtra(EXTRA_SERVER_PUBLIC_KEY, config.serverPublicKey)
            putExtra(EXTRA_SERVER_SHORT_ID, config.serverShortId)
            putExtra(EXTRA_SERVER_PATH, config.serverPath)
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
