package com.nexora.connect

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexora.connect.config.RemoteConfigClient
import com.nexora.connect.config.ServerConfig
import com.nexora.connect.config.UserConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val NEXORA_CONFIG_URL =
    "https://raw.githubusercontent.com/nexorad726-ai/nexora-connect-/main/config/nexora-config.json"

class MainActivity : ComponentActivity() {

    private var pendingLaunchAction: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("nexora_prefs", Context.MODE_PRIVATE)

        setContent {
            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                if (VpnService.prepare(this) == null) {
                    pendingLaunchAction?.invoke()
                }
                pendingLaunchAction = null
            }

            NexoraConnectScreen(
                initialSubUrl = prefs.getString("sub_url", "") ?: "",
                onSaveSubUrl = { value ->
                    prefs.edit().putString("sub_url", value).apply()
                },
                onRequestVpnPermission = { prepareIntent, onGranted ->
                    pendingLaunchAction = onGranted
                    vpnPermissionLauncher.launch(prepareIntent)
                },
                onStartVpn = { subUrl, server ->
                    val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                        action = NexoraVpnService.ACTION_START
                        putExtra("sub_url", subUrl)
                        server?.let { srv ->
                            putExtra("server_id", srv.id)
                            putExtra("server_name", srv.name)
                            putExtra("server_host", srv.host)
                            putExtra("server_port", srv.port)
                            putExtra("protocol_mode", srv.protocolMode)
                        }
                    }
                    startService(intent)
                },
                onStopVpn = {
                    val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                        action = NexoraVpnService.ACTION_STOP
                    }
                    startService(intent)
                }
            )
        }
    }

    @Composable
    private fun NexoraConnectScreen(
        initialSubUrl: String,
        onSaveSubUrl: (String) -> Unit,
        onRequestVpnPermission: (Intent, () -> Unit) -> Unit,
        onStartVpn: (String, ServerConfig?) -> Unit,
        onStopVpn: () -> Unit
    ) {
        val scope = rememberCoroutineScope()
        var isConnected by remember { mutableStateOf(false) }
        var demoMode by remember { mutableStateOf(false) }
        var subUrl by remember { mutableStateOf(initialSubUrl) }
        var statusMessage by remember { mutableStateOf("Listo para configurar") }
        var userInfoHeader by remember { mutableStateOf("Sin suscripcion cargada") }
        var activeServer by remember { mutableStateOf<ServerConfig?>(null) }

        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Color(0xFF4A85F7),
                background = Color(0xFF050607),
                surface = Color(0xFF0D0D11),
                onPrimary = Color.White,
                onBackground = Color(0xFFF2F2F7),
                onSurface = Color(0xFFF2F2F7)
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
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, Color(0xFF27272E)),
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
                                    color = Color(0xFFEAE4E7),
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

                            Text("Link de suscripcion (Marzban) o usuario")
                            OutlinedTextField(
                                value = subUrl,
                                onValueChange = {
                                    subUrl = it
                                    onSaveSubUrl(it.trim())
                                },
                                placeholder = { Text("https://tu-vps/sub/token o K5432") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    if (demoMode) {
                                        activeServer = null
                                        userInfoHeader = "DEMO | Plan 30d | 18.4 GB / 100 GB usados"
                                        statusMessage = "Suscripcion demo cargada"
                                        return@Button
                                    }
                                    val query = subUrl.trim()
                                    if (query.isBlank()) {
                                        statusMessage = "Pega un link o usuario valido primero."
                                        return@Button
                                    }
                                    statusMessage = "Consultando panel..."
                                    scope.launch {
                                        if (query.startsWith("http://") || query.startsWith("https://")) {
                                            activeServer = null
                                            userInfoHeader = fetchSubscriptionInfo(query)
                                            statusMessage = "Suscripcion verificada"
                                        } else {
                                            val resolved = resolveRemoteConfig(query)
                                            resolved.onSuccess { (user, server) ->
                                                activeServer = server
                                                userInfoHeader =
                                                    "${user.username} | ${server.name} (${server.host}:${server.port}) | Vence: ${user.expiresAt}"
                                                statusMessage = "Usuario validado"
                                            }.onFailure { err ->
                                                activeServer = null
                                                statusMessage = err.message ?: "Error al validar usuario"
                                            }
                                        }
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
                                        onStartVpn(subUrl.trim(), activeServer)
                                        isConnected = true
                                        statusMessage = "Servicio VPN iniciado (pendiente core)"
                                    }
                                }
                                if (prepareIntent != null) {
                                    onRequestVpnPermission(prepareIntent, launchVpn)
                                } else {
                                    launchVpn()
                                }
                            } else {
                                onStopVpn()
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

    private suspend fun resolveRemoteConfig(
        usernameInput: String,
        selectedServerId: String? = null
    ): Result<Pair<UserConfig, ServerConfig>> = withContext(Dispatchers.IO) {
        val cleanUser = usernameInput.trim()
        if (cleanUser.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Ingresa tu usuario"))
        }

        RemoteConfigClient(NEXORA_CONFIG_URL).fetchConfig().mapCatching { config ->
            val user = config.users.firstOrNull {
                it.username.equals(cleanUser, ignoreCase = true)
            } ?: error("Usuario no encontrado")

            require(user.status.equals("active", ignoreCase = true)) {
                "Cuenta ${user.status} (vence: ${user.expiresAt})"
            }

            val targetServerId = if (user.allowManualSwitch && !selectedServerId.isNullOrBlank()) {
                selectedServerId
            } else {
                user.assignedServerId
            }

            val server = config.servers.firstOrNull { it.id == targetServerId }
                ?: error("Servidor asignado no disponible")

            require(!server.status.equals("maintenance", ignoreCase = true)) {
                "El servidor ${server.name} esta en mantenimiento"
            }

            user to server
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
            if (userInfo != null) "HTTP $code | $userInfo" else "HTTP $code | Sin header subscription-userinfo"
        } catch (e: Exception) {
            "Error al consultar: ${e.message ?: "desconocido"}"
        }
    }
}
