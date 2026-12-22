package com.nexora.connect.tunnel

data class TunnelConfig(
    val subUrl: String,
    val serverId: String,
    val serverName: String,
    val serverHost: String,
    val serverPort: Int,
    val protocolMode: String,
    val serverSni: String = "",
    val serverPublicKey: String = "",
    val serverShortId: String = "",
    val serverPath: String = "",
    val authToken: String = ""
)

interface TunnelEngine {
    fun start(tunFd: Int, config: TunnelConfig)
    fun stop()
}

class NoOpTunnelEngine : TunnelEngine {
    override fun start(tunFd: Int, config: TunnelConfig) {
        // Marcador temporal hasta acoplar sing-box / xray / libbox
    }

    override fun stop() {
        // Limpieza de recursos del motor cuando exista uno real
    }
}

object SingBoxConfigMapper {

    fun escapeJson(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    fun buildOutboundJson(config: TunnelConfig): String {
        val mode = config.protocolMode.trim().lowercase()
        val tag = escapeJson(config.serverId.ifBlank { "nexora-out" })
        val server = escapeJson(config.serverHost.trim())
        val port = config.serverPort.coerceIn(1, 65535)
        val sni = escapeJson(config.serverSni.trim())
        val publicKey = escapeJson(config.serverPublicKey.trim())
        val shortId = escapeJson(config.serverShortId.trim())
        val path = escapeJson(config.serverPath.trim())
        val token = escapeJson(config.authToken.trim())

        return when {
            mode.contains("reality") || mode == "vless" -> """
                {
                  "type": "vless",
                  "tag": "$tag",
                  "server": "$server",
                  "server_port": $port,
                  "uuid": "$token",
                  "flow": "xtls-rprx-vision",
                  "tls": {
                    "enabled": true,
                    "server_name": "$sni",
                    "utls": { "enabled": true, "fingerprint": "chrome" },
                    "reality": {
                      "enabled": true,
                      "public_key": "$publicKey",
                      "short_id": "$shortId"
                    }
                  }
                }
            """.trimIndent()

            mode == "trojan" -> """
                {
                  "type": "trojan",
                  "tag": "$tag",
                  "server": "$server",
                  "server_port": $port,
                  "password": "$token",
                  "transport": { "type": "ws", "path": "$path" },
                  "tls": { "enabled": true, "server_name": "$sni" }
                }
            """.trimIndent()

            else -> """
                {
                  "type": "vmess",
                  "tag": "$tag",
                  "server": "$server",
                  "server_port": $port,
                  "uuid": "$token",
                  "security": "auto",
                  "transport": { "type": "ws", "path": "$path" }
                }
            """.trimIndent()
        }
    }

    fun buildConfigJson(config: TunnelConfig, tunFd: Int): String {
        val outbound = buildOutboundJson(config)
        val tag = escapeJson(config.serverId.ifBlank { "nexora-out" })
        return """
            {
              "log": { "level": "warn" },
              "inbounds": [
                {
                  "type": "tun",
                  "tag": "tun-in",
                  "interface_name": "nexora0",
                  "inet4_address": "10.66.0.2/32",
                  "mtu": 1400,
                  "auto_route": false,
                  "file_descriptor": $tunFd
                }
              ],
              "outbounds": [
                $outbound,
                { "type": "direct", "tag": "direct" }
              ],
              "route": { "final": "$tag" }
            }
        """.trimIndent()
    }
}

object CoreRuntimeBridge {
    fun isLibboxAvailable(): Boolean = runCatching {
        Class.forName("io.nekohasekai.libbox.Libbox")
        true
    }.getOrDefault(false)
}

class NativeCoreTunnelEngine(
    private val onError: (String) -> Unit = {}
) : TunnelEngine {

    @Volatile
    private var running = false

    override fun start(tunFd: Int, config: TunnelConfig) {
        if (tunFd <= 0) {
            running = false
            onError("Descriptor TUN invalido: $tunFd")
            return
        }

        if (config.serverHost.isBlank()) {
            running = false
            onError("Host de servidor vacio para ${config.serverId}")
            return
        }

        val singBoxJson = SingBoxConfigMapper.buildConfigJson(config, tunFd)
        if (singBoxJson.isBlank()) {
            running = false
            onError("No se pudo generar configuracion sing-box")
            return
        }

        if (!CoreRuntimeBridge.isLibboxAvailable()) {
            running = false
            onError("Motor libbox no disponible en el APK")
            return
        }

        // TODO: Invocar instancia real de libbox con singBoxJson y tunFd
        running = true
    }

    override fun stop() {
        if (!running) return
        // TODO: Detener instancia nativa y liberar recursos
        running = false
    }
}
