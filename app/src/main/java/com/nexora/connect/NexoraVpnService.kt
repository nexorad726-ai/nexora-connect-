package com.nexora.connect

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

class NexoraVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) {
            stopVpn()
            return START_NOT_STICKY
        }
        if (vpnInterface == null) {
            vpnInterface = Builder()
                .setSession("Nexora Connect")
                .setMtu(1500)
                .addAddress("10.0.0.2", 32)
                .addDnsServer("1.1.1.1")
                .establish()
        }
        return START_STICKY
    }

    private fun stopVpn() {
        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_CONNECT = "com.nexora.connect.CONNECT"
        const val ACTION_DISCONNECT = "com.nexora.connect.DISCONNECT"
    }
}
