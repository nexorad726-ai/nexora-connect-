package com.nexora.connect

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor

class NexoraVpnService : VpnService() {
    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                stopSelf()
                START_NOT_STICKY
            }
            ACTION_START, null -> {
                startVpn(intent)
                START_STICKY
            }
            else -> START_NOT_STICKY
        }
    }

    private fun startVpn(intent: Intent?) {
        if (vpnInterface != null) return

        val address = intent?.getStringExtra(EXTRA_ADDRESS)?.takeIf { it.isNotBlank() } ?: "10.66.0.2"
        val dns = intent?.getStringExtra(EXTRA_DNS)?.takeIf { it.isNotBlank() } ?: "1.1.1.1"
        val mtu = intent?.getIntExtra(EXTRA_MTU, 1400)?.takeIf { it in 576..1500 } ?: 1400

        val builder = Builder()
            .setSession("Nexora Connect")
            .addAddress(address, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(dns)
            .setMtu(mtu)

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
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_DNS = "extra_dns"
        const val EXTRA_MTU = "extra_mtu"
    }
}
