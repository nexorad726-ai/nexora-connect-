package com.nexora.connect.config

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ServerConfig(
    val id: String,
    val name: String,
    val group: String,
    val protocolMode: String,
    val host: String,
    val port: Int,
    val status: String,
    val sni: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val path: String = ""
)

data class UserConfig(
    val username: String,
    val status: String,
    val expiresAt: String,
    val assignedServerId: String,
    val allowManualSwitch: Boolean,
    val maxSessions: Int,
    val subUrl: String = ""
)

data class RemoteConfig(
    val version: Int,
    val servers: List<ServerConfig>,
    val users: List<UserConfig>
)

class RemoteConfigClient(private val configUrl: String) {

    private fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val value = optString(key, fallback).trim()
        return if (value.equals("null", ignoreCase = true)) fallback else value
    }

    fun fetchConfig(): Result<RemoteConfig> = runCatching {
        val conn = (URL(configUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Cache-Control", "no-cache")
        }

        val body = try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code al descargar config remota")
            }
            text
        } finally {
            conn.disconnect()
        }

        val root = JSONObject(body)

        val serversJson = root.optJSONArray("servers")
        val servers = buildList {
            if (serversJson != null) {
                for (i in 0 until serversJson.length()) {
                    val s = serversJson.optJSONObject(i) ?: continue
                    add(
                        ServerConfig(
                            id = s.optCleanString("id"),
                            name = s.optCleanString("name"),
                            group = s.optCleanString("group"),
                            protocolMode = s.optCleanString("protocol_mode"),
                            host = s.optCleanString("host"),
                            port = s.optInt("port", 443),
                            status = s.optCleanString("status", "offline"),
                            sni = s.optCleanString("sni"),
                            publicKey = s.optCleanString("public_key"),
                            shortId = s.optCleanString("short_id"),
                            path = s.optCleanString("path")
                        )
                    )
                }
            }
        }

        val usersJson = root.optJSONArray("users")
        val users = buildList {
            if (usersJson != null) {
                for (i in 0 until usersJson.length()) {
                    val u = usersJson.optJSONObject(i) ?: continue
                    add(
                        UserConfig(
                            username = u.optCleanString("username"),
                            status = u.optCleanString("status", "blocked"),
                            expiresAt = u.optCleanString("expires_at"),
                            assignedServerId = u.optCleanString("assigned_server_id"),
                            allowManualSwitch = u.optBoolean("allow_manual_switch", false),
                            maxSessions = u.optInt("max_sessions", 1),
                            subUrl = u.optCleanString("sub_url")
                        )
                    )
                }
            }
        }

        RemoteConfig(
            version = root.optInt("version", 1),
            servers = servers,
            users = users
        )
    }
}
