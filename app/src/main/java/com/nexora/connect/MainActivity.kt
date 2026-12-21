package com.nexora.connect

import android.app.Activity
import android.content.Context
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

    private val prefs by lazy {
        getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedSubUrl = prefs.getString("sub_url", "") ?: ""

        setContent {
            val scope = rememberCoroutineScope()
            var subUrl by remember { mutableStateOf(savedSubUrl) }
            var demoMode by remember { mutableStateOf(true) }
            var isConnected by remember { mutableStateOf(false) }
            var statusMessage by remember { mutableStateOf("Listo para configurar") }
            var userInfoHeader by remember { mutableStateOf("Sin suscripcion cargada") }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4A85F7),
                    background = Color(0xFF050607),
                    surface = Color(0xFF0D0D11),
                    onPrimary = Color.White,
                    onBackground = Color(0xFFF7F7F8),
                    onSurface = Color(0xFFF7F7F8)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF050607))
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "NEXORA CONNECT",
                            color = Color(0xFF4A85F7),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            if (isConnected) "Conectado" else "Desconectado",
                            color = if (isConnected) Color(0xFF4ADE80) else Color(0xFFFF8787),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF27272E), RoundedCornerShape(16.dp)),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0D11)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Modo Demo (sin VPS)",
                                        color = Color(0xFFE4E4E7),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Switch(
                                        checked = demoMode,
                                        enabled = !isConnected,
                                        onCheckedChange = { enabled ->
                                            demoMode = enabled
                                            if (enabled) {
                                                statusMessage = "Modo demo activo"
                                            } else {
                                                statusMessage = "Modo servidor real (Marzban)"
                                                if (userInfoHeader.startsWith("DEMO")) {
                                                    userInfoHeader = "Sin suscripcion cargada"
                                                }
                                            }
                                        }
                                    )
                                }

                                Text(
                                    "Link de suscripcion (Marzban)",
                                    color = Color(0xFFE4E4E7),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = subUrl,
                                    onValueChange = {
                                        subUrl = it
                                        prefs.edit().putString("sub_url", it.trim()).apply()
                                    },
                                    placeholder = { Text("https://tu-vps/sub/token") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Button(
                                    onClick = {
                                        if (demoMode) {
                                            userInfoHeader = "DEMO | Plan 30d | 18.4 GB / 100 GB usados"
                                            statusMessage = "Suscripcion demo cargada"
                                            return@Button
                                        }
                                        if (subUrl.isBlank()) {
                                            statusMessage = "Pega un link valido primero."
                                            return@Button
                                        }
                                        statusMessage = "Consultando panel..."
                                        scope.launch {
                                            userInfoHeader = fetchSubscriptionInfo(subUrl.trim())
                                            statusMessage = "Suscripcion verificada"
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF24242C))
                                ) {
                                    Text("Actualizar consumo y vencimiento")
                                }

                                Text(userInfoHeader, color = Color(0xFF4A85F7), fontSize = 12.sp)
                            }
                        }

                        Button(
                            onClick = {
                                if (!isConnected) {
                                    val prepareIntent = VpnService.prepare(this@MainActivity)
                                    val launchVpn = {
                                        if (demoMode) {
                                            isConnected = true
                                            statusMessage = "Demo conectada (sin trafico real)"
                                        } else {
                                            val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                                                action = NexoraVpnService.ACTION_START
                                                putExtra("sub_url", subUrl.trim())
                                            }
                                            startService(intent)
                                            isConnected = true
                                            statusMessage = "Servicio VPN iniciado (pendiente core)"
                                        }
                                    }
                                    if (prepareIntent != null) {
                                        onVpnPermissionGranted = launchVpn
                                        vpnPermissionLauncher.launch(prepareIntent)
                                    } else {
                                        launchVpn()
                                    }
                                } else {
                                    val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                                        action = NexoraVpnService.ACTION_STOP
                                    }
                                    startService(intent)
                                    isConnected = false
                                    statusMessage = "Servicio detenido"
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isConnected) Color(0xFFEF4444) else Color(0xFF4A85F7)
                            )
                        ) {
                            Text(
                                if (isConnected) "DESCONECTAR" else "CONECTAR",
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            )
                        }

                        Text(statusMessage, color = Color(0xFFA1A1AA), fontSize = 12.sp)
                    }
                }
            }
        }
    }

    private suspend fun fetchSubscriptionInfo(urlStr: String): String = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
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
