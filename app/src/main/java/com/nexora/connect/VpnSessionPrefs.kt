package com.nexora.connect

import android.content.Context

data class VpnSessionState(
    val isConnected: Boolean,
    val statusMessage: String
)

object VpnSessionPrefs {
    private const val PREFS_NAME = "nexora_prefs"
    private const val KEY_CONNECTED = "is_connected"
    private const val KEY_STATUS = "status_message"

    fun read(context: Context): VpnSessionState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return VpnSessionState(
            isConnected = prefs.getBoolean(KEY_CONNECTED, false),
            statusMessage = prefs.getString(KEY_STATUS, "Listo para conectar").orEmpty()
        )
    }

    fun write(context: Context, statusMessage: String, isConnected: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONNECTED, isConnected)
            .putString(KEY_STATUS, statusMessage)
            .apply()
    }
}
