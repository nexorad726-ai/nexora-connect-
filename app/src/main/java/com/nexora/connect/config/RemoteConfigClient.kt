package com.nexora.connect.config

import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

data class ServerConfig(
    val id: String,
    val name: String,
    val group: String,
    val protocolMode: String,
    val host: String,
    val port: Int,
    val status: String
)

data class UserConfig(
    val username: String,
    val status: String,
    val expiresAt: String,
    val assignedServerId: String,
    val allowManualSwitch: Boolean,
    val maxSessions: Int
)

data class RemoteConfig(
    val version: Int,
    val servers: List<ServerConfig>,
    val users: List<UserConfig>
)

class RemoteConfigClient(private val configUrl: String) {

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
                            id = s.optString("id"),
                            name = s.optString("name"),
                            group = s.optString("group"),
                            protocolMode = s.optString("protocol_mode"),
                            host = s.optString("host"),
                            port = s.optInt("port", 443),
                            status = s.optString("status", "offline")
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
                            username = u.optString("username"),
                            status = u.optString("status", "blocked"),
                            expiresAt = u.optString("expires_at"),
                            assignedServerId = u.optString("assigned_server_id"),
                            allowManualSwitch = u.optBoolean("allow_manual_switch", false),
                            maxSessions = u.optInt("max_sessions", 1)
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
