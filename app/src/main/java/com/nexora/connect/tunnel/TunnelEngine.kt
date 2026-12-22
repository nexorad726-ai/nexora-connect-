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
