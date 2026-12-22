package com.nexora.connect

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    NexoraVpnControls(
                        subUrl = "",
                        serverId = "",
                        serverName = "Nexora Server",
                        serverHost = "",
                        serverPort = 443,
                        protocolMode = "vless",
                        serverSni = "",
                        serverPublicKey = "",
                        serverShortId = "",
                        serverPath = "/",
                        authToken = ""
                    )
                }
            }
        }
    }
}

@Composable
fun NexoraVpnControls(
    subUrl: String,
    serverId: String,
    serverName: String,
    serverHost: String,
    serverPort: Int,
    protocolMode: String,
    serverSni: String,
    serverPublicKey: String,
    serverShortId: String,
    serverPath: String,
    authToken: String
) {
    val context: Context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var sessionState by remember { mutableStateOf(VpnSessionPrefs.read(context)) }
    var pendingStartIntent by remember { mutableStateOf<Intent?>(null) }

    fun buildStartIntent(): Intent = Intent(context, NexoraVpnService::class.java).apply {
        action = NexoraVpnService.ACTION_START
        putExtra("sub_url", subUrl)
        putExtra("server_id", serverId)
        putExtra("server_name", serverName)
        putExtra("server_host", serverHost)
        putExtra("server_port", serverPort)
        putExtra("protocol_mode", protocolMode)
        putExtra("server_sni", serverSni)
        putExtra("server_public_key", serverPublicKey)
        putExtra("server_short_id", serverShortId)
        putExtra("server_path", serverPath)
        putExtra("auth_token", authToken)
    }

    fun startVpn(intent: Intent) {
        ContextCompat.startForegroundService(context, intent)
        VpnSessionPrefs.write(context, "Iniciando VPN...", isConnected = true)
        sessionState = VpnSessionPrefs.read(context)
    }

    fun stopVpn() {
        val intent = Intent(context, NexoraVpnService::class.java).apply {
            action = NexoraVpnService.ACTION_STOP
        }
        context.startService(intent)
        VpnSessionPrefs.write(context, "Deteniendo VPN...", isConnected = false)
        sessionState = VpnSessionPrefs.read(context)
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingStartIntent?.let { startVpn(it) }
        } else {
            VpnSessionPrefs.write(context, "Permiso VPN cancelado", isConnected = false)
            sessionState = VpnSessionPrefs.read(context)
        }
        pendingStartIntent = null
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                sessionState = VpnSessionPrefs.read(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = serverName)
        Text(text = sessionState.statusMessage)
        Button(
            onClick = {
                if (sessionState.isConnected) {
                    stopVpn()
                } else {
                    val startIntent = buildStartIntent()
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent != null) {
                        pendingStartIntent = startIntent
                        vpnPermissionLauncher.launch(prepareIntent)
                    } else {
                        startVpn(startIntent)
                    }
                }
            }
        ) {
            Text(text = if (sessionState.isConnected) "Desconectar" else "Conectar")
        }
    }
}
