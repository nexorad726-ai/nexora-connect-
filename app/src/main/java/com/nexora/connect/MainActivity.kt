package com.nexora.connect

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    private var onVpnPermissionGranted: (() -> Unit)? = null
    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) onVpnPermissionGranted?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val scope = rememberCoroutineScope()
            var subUrl by remember { mutableStateOf("") }
            var isConnected by remember { mutableStateOf(false) }
            var statusMessage by remember { mutableStateOf("Listo para configurar") }
            var userInfoHeader by remember { mutableStateOf("Sin suscripcion cargada") }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFA855F7),
                    background = Color(0xFF050507),
                    surface = Color(0xFF0D0D11),
                    onPrimary = Color.White,
                    onBackground = Color(0xFFF7F7FB),
                    onSurface = Color(0xFFF7F7FB)
                )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF050507)).padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("NEXORA CONNECT", color = Color(0xFFA855F7), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
                        Text(if (isConnected) "Conectado" else "Desconectado", color = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF7F7FB), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Card(
                            modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF27212E), RoundedCornerShape(16.dp)),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0D11)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Link de suscripcion (Marzban)", color = Color(0xFFBBBBBB), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(value = subUrl, onValueChange = { subUrl = it }, placeholder = { Text("https://tu-vps/sub/...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        if (subUrl.isBlank()) { statusMessage = "Pega un link valido primero."; return@Button }
                                        statusMessage = "Consultando panel..."
                                        scope.launch {
                                            userInfoHeader = fetchSubscriptionInfo(subUrl.trim())
                                            statusMessage = "Suscripcion verificada"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF24242C))
                                ) { Text("Actualizar consumo y vencimiento") }
                                Text(userInfoHeader, color = Color(0xFFA855F7), fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = {
                                if (!isConnected) {
                                    val prepareIntent = VpnService.prepare(this@MainActivity)
                                    val launchVpn = {
                                        startService(Intent(this@MainActivity, NexoraVpnService::class.java).setAction(NexoraVpnService.ACTION_CONNECT))
                                        isConnected = true
                                        statusMessage = "Interfaz VPN iniciada (falta nucleo Xray para trafico real)"
                                    }
                                    if (prepareIntent != null) {
                                        onVpnPermissionGranted = launchVpn
                                        vpnPermissionLauncher.launch(prepareIntent)
                                    } else launchVpn()
                                } else {
                                    startService(Intent(this@MainActivity, NexoraVpnService::class.java).setAction(NexoraVpnService.ACTION_DISCONNECT))
                                    isConnected = false
                                    statusMessage = "Servicio detenido"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (isConnected) Color(0xFF3F3F46) else Color(0xFF9333EA))
                        ) { Text(if (isConnected) "DESCONECTAR" else "CONECTAR", fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp) }
                        Text(statusMessage, color = Color(0xFF888888), fontSize = 12.sp)
                    }
                }
            }
        }
    }

    private suspend fun fetchSubscriptionInfo(urlStr: String): String = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000; requestMethod = "GET"
            }
            val code = conn.responseCode
            val userInfo = conn.getHeaderField("subscription-userinfo")
            conn.disconnect()
            if (userInfo != null) "HTTP $code · $userInfo" else "HTTP $code · Sin header subscription-userinfo"
        } catch (e: Exception) {
            "Error al consultar: ${e.message ?: "desconocido"}"
        }
    }
}
