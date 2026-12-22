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
    val serverPath: String = ""
)

interface TunnelEngine {
    fun start(tunFd: Int, config: TunnelConfig)
    fun stop()
}

class NoOpTunnelEngine : TunnelEngine {
    override fun start(tunFd: Int, config: TunnelConfig) {
        // Marcador temporal hasta acoplar sing-box / Xray / libbox
    }

    override fun stop() {
        // Limpieza de recursos del motor cuando exista uno real
    }
}

class NativeCoreTunnelEngine(
    private val onError: (String) -> Unit = {}
) : TunnelEngine {

    @Volatile
    private var running = false

    override fun start(tunFd: Int, config: TunnelConfig) {
        if (tunFd < 0) {
            onError("Descriptor TUN invalido: $tunFd")
            return
        }
        if (config.serverHost.isBlank()) {
            onError("Host de servidor vacio para ${config.serverId}")
            return
        }

        // TODO: mapear config a JSON/perfil de sing-box o Xray y arrancar libbox/core
        running = true
    }

    override fun stop() {
        if (!running) return
        // TODO: detener instancia nativa y liberar recursos
        running = false
    }
}
