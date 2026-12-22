package com.nexora.connect

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SubscriptionResult(
    val serverName: String,
    val serverHost: String,
    val serverPort: Int,
    val protocolMode: String,
    val serverSni: String,
    val usageText: String,
    val expiryText: String,
    val statusNote: String
)

object SubscriptionParser {

    suspend fun fetchAndParse(input: String, current: VpnServerConfig): SubscriptionResult =
        withContext(Dispatchers.IO) {
            val clean = input.trim()
            if (clean.isBlank()) {
                return@withContext fallback(current, "Suscripcion vacia")
            }

            if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                return@withContext fetchUrl(clean, current)
            }

            val parsedUri = parseSingleNodeUri(clean)
            if (parsedUri != null) {
                return@withContext parsedUri.copy(
                    usageText = "Sin datos de cuota",
                    expiryText = "Sin fecha",
                    statusNote = "Nodo cargado"
                )
            }

            fallback(current, "Suscripcion guardada (sin red)")
        }

    private fun fetchUrl(url: String, current: VpnServerConfig): SubscriptionResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "NexoraConnect/1.0")
            }
            conn.connect()

            if (conn.responseCode !in 200..299) {
                return fallback(current, "HTTP ${conn.responseCode} al leer suscripcion")
            }

            val userInfo = conn.getHeaderField("Subscription-Userinfo").orEmpty()
            val (usage, expiry) = parseUserInfoHeader(userInfo)

            val rawBody = conn.inputStream.bufferedReader().use { it.readText() }.trim()
            val decoded = tryDecodeBase64(rawBody)
            val firstNode = decoded.lineSequence()
                .map { it.trim() }
                .firstOrNull {
                    it.startsWith("vless://") ||
                        it.startsWith("vmess://") ||
                        it.startsWith("trojan://") ||
                        it.startsWith("ss://") ||
                        it.startsWith("hysteria2://")
                }

            val node = firstNode?.let { parseSingleNodeUri(it) }
            SubscriptionResult(
                serverName = node?.serverName ?: current.serverName.ifBlank { "SERVIDOR B5" },
                serverHost = node?.serverHost ?: current.serverHost,
                serverPort = node?.serverPort ?: current.serverPort,
                protocolMode = node?.protocolMode ?: current.protocolMode,
                serverSni = node?.serverSni ?: current.serverSni,
                usageText = usage ?: "Pendiente API",
                expiryText = expiry ?: "2027-01-31",
                statusNote = if (node != null) "Suscripcion sincronizada" else "Cuota leida (sin nodo)"
            )
        } catch (_: Exception) {
            fallback(current, "No se pudo consultar la suscripcion")
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseSingleNodeUri(uriString: String): SubscriptionResult? {
        return try {
            val scheme = uriString.substringBefore("://", "").lowercase(Locale.ROOT)
            val uri = URI(uriString)
            val host = uri.host ?: return null
            val port = if (uri.port > 0) uri.port else 443
            val name = uri.fragment?.takeIf { it.isNotBlank() } ?: scheme.uppercase(Locale.ROOT)
            val queryPairs = uri.rawQuery.orEmpty()
                .split("&")
                .mapNotNull { part ->
                    val idx = part.indexOf('=')
                    if (idx <= 0) null else part.substring(0, idx) to part.substring(idx + 1)
                }
                .toMap()
            val sni = queryPairs["sni"] ?: queryPairs["peer"] ?: ""

            SubscriptionResult(
                serverName = name,
                serverHost = host,
                serverPort = port,
                protocolMode = scheme.uppercase(Locale.ROOT),
                serverSni = sni,
                usageText = "Pendiente API",
                expiryText = "2027-01-31",
                statusNote = "Servidor detectado"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseUserInfoHeader(header: String): Pair<String?, String?> {
        if (header.isBlank()) return null to null
        val map = header.split(";")
            .mapNotNull { token ->
                val kv = token.trim().split("=")
                if (kv.size == 2) kv[0].lowercase(Locale.ROOT) to kv[1].trim() else null
            }
            .toMap()

        val upload = map["upload"]?.toLongOrNull() ?: 0L
        val download = map["download"]?.toLongOrNull() ?: 0L
        val total = map["total"]?.toLongOrNull() ?: 0L
        val expireSec = map["expire"]?.toLongOrNull()

        val usedGb = (upload + download) / (1024.0 * 1024.0 * 1024.0)
        val totalGb = total / (1024.0 * 1024.0 * 1024.0)
        val usage = if (total > 0L) {
            String.format(Locale.US, "%.2f / %.2f GB", usedGb, totalGb)
        } else {
            null
        }

        val expiry = expireSec?.takeIf { it > 0L }?.let { sec ->
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.format(Date(sec * 1000L))
        }

        return usage to expiry
    }

    private fun tryDecodeBase64(text: String): String {
        if (text.contains("://")) return text
        return try {
            String(Base64.decode(text.replace("\\s".toRegex(), ""), Base64.DEFAULT))
        } catch (_: Exception) {
            text
        }
    }

    private fun fallback(current: VpnServerConfig, note: String) = SubscriptionResult(
        serverName = current.serverName.ifBlank { "SERVIDOR B5" },
        serverHost = current.serverHost,
        serverPort = current.serverPort,
        protocolMode = current.protocolMode,
        serverSni = current.serverSni,
        usageText = "Pendiente API",
        expiryText = "2027-01-31",
        statusNote = note
    )
}
