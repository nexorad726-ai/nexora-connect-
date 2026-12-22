package com.nexora.connect

import android.content.Context

data class VpnServerConfig(
    val subUrl: String = "",
    val serverId: String = "",
    val serverName: String = "Nexora Server",
    val serverHost: String = "",
    val serverPort: Int = 443,
    val protocolMode: String = "vless",
    val serverSni: String = "",
    val serverPublicKey: String = "",
    val serverShortId: String = "",
    val serverPath: String = "/",
    val authToken: String = ""
)

typealias VpnConfig = VpnServerConfig

object VpnConfigPrefs {
    private const val PREFS_NAME = "nexora_vpn_config"

    fun read(context: Context): VpnServerConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VpnServerConfig(
            subUrl = prefs.getString("sub_url", "") ?: "",
            serverId = prefs.getString("server_id", "") ?: "",
            serverName = prefs.getString("server_name", "Nexora Server") ?: "Nexora Server",
            serverHost = prefs.getString("server_host", "") ?: "",
            serverPort = prefs.getInt("server_port", 443),
            protocolMode = prefs.getString("protocol_mode", "vless") ?: "vless",
            serverSni = prefs.getString("server_sni", "") ?: "",
            serverPublicKey = prefs.getString("server_public_key", "") ?: "",
            serverShortId = prefs.getString("server_short_id", "") ?: "",
            serverPath = prefs.getString("server_path", "/") ?: "/",
            authToken = prefs.getString("auth_token", "") ?: ""
        )
    }

    fun write(context: Context, config: VpnServerConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("sub_url", config.subUrl.trim())
            .putString("server_id", config.serverId.trim())
            .putString("server_name", config.serverName.trim().ifEmpty { "Nexora Server" })
            .putString("server_host", config.serverHost.trim())
            .putInt("server_port", config.serverPort.coerceIn(1, 65535))
            .putString("protocol_mode", config.protocolMode.trim().ifEmpty { "vless" })
            .putString("server_sni", config.serverSni.trim())
            .putString("server_public_key", config.serverPublicKey.trim())
            .putString("server_short_id", config.serverShortId.trim())
            .putString("server_path", config.serverPath.trim().ifEmpty { "/" })
            .putString("auth_token", config.authToken.trim())
            .apply()
    }
}
