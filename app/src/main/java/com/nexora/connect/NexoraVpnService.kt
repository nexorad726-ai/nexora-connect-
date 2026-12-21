package com.nexora.connect

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

class NexoraVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startVpn()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startVpn() {
        if (vpnInterface != null) return
        val builder = Builder()
            .setSession("Nexora Connect")
            .addAddress("10.66.0.2", 32)
            .addRoute("0.0.0.0", 0)
            .setMtu(1400)
        vpnInterface = builder.establish()
    }

    private fun stopVpn() {
        try {
            vpnInterface?.close()
        } catch (_: Exception) {
        } finally {
            vpnInterface = null
        }
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.nexora.connect.START"
        const val ACTION_STOP = "com.nexora.connect.STOP"
    }
}
