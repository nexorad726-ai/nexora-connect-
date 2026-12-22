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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nexora.connect.config.RemoteConfigClient
import com.nexora.connect.config.ServerConfig
import com.nexora.connect.config.UserConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val NEXORA_CONFIG_URL =
    "https://raw.githubusercontent.com/nexorad726-ai/nexora-connect-/main/config/nexora-config.json"

private data class SubscriptionCheck(
    val allowed: Boolean,
    val reason: String
)

private fun todayIsoDate(): String {
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return formatter.format(Date())
}

private fun validateSubscription(
    user: UserConfig,
    todayIso: String = todayIsoDate()
): SubscriptionCheck {
    val normalizedStatus = user.status.trim().lowercase(Locale.ROOT)
    if (normalizedStatus != "active") {
        return SubscriptionCheck(
            allowed = false,
            reason = "Usuario ${user.username} (${user.status})"
        )
    }

    val exp = user.expiresAt.trim()
    if (exp.isNotEmpty() && exp < todayIso) {
        return SubscriptionCheck(
            allowed = false,
            reason = "Suscripcion vencida el $exp"
        )
    }

    return SubscriptionCheck(
        allowed = true,
        reason = "Suscripcion valida"
    )
}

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

            val scope = rememberCoroutineScope()
            val configClient = remember { RemoteConfigClient(NEXORA_CONFIG_URL) }

            var demoMode by remember {
                mutableStateOf(prefs.getBoolean("demo_mode", false))
            }
            var subscriptionInput by remember {
                mutableStateOf(prefs.getString("sub_input", "K5432") ?: "K5432")
            }
            var isConnected by remember {
                mutableStateOf(prefs.getBoolean("is_connected", false))
            }
            var activeUser by remember { mutableStateOf<UserConfig?>(null) }
            var activeServer by remember { mutableStateOf<ServerConfig?>(null) }
            var availableServers by remember { mutableStateOf<List<ServerConfig>>(emptyList()) }
            var userInfoHeader by remember {
                mutableStateOf(prefs.getString("user_info_header", "Sin suscripcion cargada") ?: "Sin suscripcion cargada")
            }
            var statusMessage by remember {
                mutableStateOf(prefs.getString("status_message", "Listo para conectar") ?: "Listo para conectar")
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        val vpnPrepared = VpnService.prepare(this@MainActivity)
                        if (vpnPrepared != null && isConnected) {
                            isConnected = false
                            statusMessage = "Servicio VPN detenido"
                            prefs.edit()
                                .putBoolean("is_connected", false)
                                .putString("status_message", statusMessage)
                                .apply()
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            fun startVpnWithConfig(query: String, server: ServerConfig) {
                val resolvedSubUrl = query.ifBlank { activeUser?.subUrl.orEmpty() }
                val launch: () -> Unit = {
                    val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                        action = NexoraVpnService.ACTION_START
                        putExtra("sub_url", resolvedSubUrl)
                        putExtra("server_id", server.id)
                        putExtra("server_name", server.name)
                        putExtra("server_host", server.host)
                        putExtra("server_port", server.port)
                        putExtra("protocol_mode", server.protocolMode)
                        putExtra("server_sni", server.sni)
                        putExtra("server_public_key", server.publicKey)
                        putExtra("server_short_id", server.shortId)
                        putExtra("server_path", server.path)
                    }
                    ContextCompat.startForegroundService(this@MainActivity, intent)
                    isConnected = true
                    statusMessage = "Servicio VPN iniciado (pendiente core)"
                    prefs.edit()
                        .putBoolean("is_connected", true)
                        .putString("status_message", statusMessage)
                        .apply()
                }

                val prepareIntent = VpnService.prepare(this@MainActivity)
                if (prepareIntent != null) {
                    pendingLaunchAction = launch
                    vpnPermissionLauncher.launch(prepareIntent)
                } else {
                    launch()
                }
            }

            fun stopVpn() {
                val intent = Intent(this@MainActivity, NexoraVpnService::class.java).apply {
                    action = NexoraVpnService.ACTION_STOP
                }
                startService(intent)
                isConnected = false
                statusMessage = "Servicio VPN detenido"
                prefs.edit()
                    .putBoolean("is_connected", false)
                    .putString("status_message", statusMessage)
                    .apply()
            }

            fun refreshSubscription(rawQuery: String, connectAfter: Boolean) {
                val query = rawQuery.trim()
                prefs.edit().putString("sub_input", query).apply()

                if (demoMode) {
                    val demoServer = ServerConfig(
                        id = "demo-1",
                        name = "Demo Edge",
                        group = "demo",
                        protocolMode = "DEMO",
                        host = "127.0.0.1",
                        port = 443,
                        status = "online"
                    )
                    activeUser = null
                    activeServer = demoServer
                    availableServers = listOf(demoServer)
                    userInfoHeader = "Modo Demo | Demo Edge (127.0.0.1:443)"
                    statusMessage = "Configuracion demo cargada"
                    prefs.edit().putString("user_info_header", userInfoHeader).apply()
                    if (connectAfter) {
                        startVpnWithConfig(query, demoServer)
                    }
                    return
                }

                if (query.isBlank()) {
                    activeUser = null
                    activeServer = null
                    availableServers = emptyList()
                    userInfoHeader = "Sin suscripcion cargada"
                    statusMessage = "Ingresa un usuario o link de suscripcion"
                    return
                }

                statusMessage = "Consultando panel remoto..."

                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        configClient.fetchConfig()
                    }

                    result.onSuccess { remoteConfig ->
                        val usersList: List<UserConfig> = remoteConfig.users
                        val serversList: List<ServerConfig> = remoteConfig.servers
                        availableServers = serversList

                        val matchedUser: UserConfig? = usersList.firstOrNull {
                            it.username.equals(query, ignoreCase = true)
                        }

                        if (matchedUser == null) {
                            activeUser = null
                            activeServer = null
                            userInfoHeader = "Sin suscripcion cargada"
                            statusMessage = "Usuario '$query' no encontrado en config remota"
                            prefs.edit()
                                .putString("user_info_header", userInfoHeader)
                                .putString("status_message", statusMessage)
                                .apply()
                            return@onSuccess
                        }

                        val check = validateSubscription(matchedUser)
                        if (!check.allowed) {
                            activeUser = matchedUser
                            activeServer = null
                            userInfoHeader = check.reason
                            statusMessage = "Conexion bloqueada desde config remota"
                            prefs.edit()
                                .putString("user_info_header", userInfoHeader)
                                .putString("status_message", statusMessage)
                                .apply()
                            return@onSuccess
                        }

                        val assignedServer: ServerConfig? = serversList.firstOrNull {
                            it.id.equals(matchedUser.assignedServerId, ignoreCase = true)
                        } ?: serversList.firstOrNull()

                        activeUser = matchedUser
                        activeServer = if (matchedUser.allowManualSwitch && activeServer != null &&
                            serversList.any { it.id.equals(activeServer?.id, ignoreCase = true) }
                        ) {
                            activeServer
                        } else {
                            assignedServer
                        }

                        val chosenServer = activeServer
                        val serverLabel = chosenServer?.let {
                            "${it.name} (${it.host}:${it.port})"
                        } ?: "Sin servidor"
                        val expLabel = matchedUser.expiresAt.ifBlank { "N/A" }

                        userInfoHeader = "${matchedUser.username} | $serverLabel | Vence: $expLabel"
                        statusMessage = "Suscripcion validada (v${remoteConfig.version})"
                        prefs.edit()
                            .putString("user_info_header", userInfoHeader)
                            .putString("status_message", statusMessage)
                            .apply()

                        if (connectAfter && chosenServer != null) {
                            startVpnWithConfig(query, chosenServer)
                        }
                    }.onFailure { err ->
                        activeUser = null
                        activeServer = null
                        availableServers = emptyList()
                        userInfoHeader = "Sin suscripcion cargada"
                        statusMessage = "${err.javaClass.simpleName}: ${err.message ?: "error sin detalle"}"
                        prefs.edit()
                            .putString("user_info_header", userInfoHeader)
                            .putString("status_message", statusMessage)
                            .apply()
                    }
                }
            }

            val canConnect = demoMode || isConnected || (
                activeUser != null &&
                    activeServer != null &&
                    validateSubscription(activeUser!!).allowed
                )

            NexoraConnectScreen(
                demoMode = demoMode,
                onDemoModeChange = { enabled ->
                    demoMode = enabled
                    prefs.edit().putBoolean("demo_mode", enabled).apply()
                },
                subscriptionInput = subscriptionInput,
                onSubscriptionInputChange = { subscriptionInput = it },
                servers = availableServers,
                selectedServer = activeServer,
                allowManualSwitch = activeUser?.allowManualSwitch == true,
                onSelectServer = { chosen ->
                    activeServer = chosen
                    val expLabel = activeUser?.expiresAt?.ifBlank { "N/A" } ?: "N/A"
                    val userLabel = activeUser?.username ?: "Demo"
                    userInfoHeader = "$userLabel | ${chosen.name} (${chosen.host}:${chosen.port}) | Vence: $expLabel"
                    prefs.edit().putString("user_info_header", userInfoHeader).apply()
                },
                isConnected = isConnected,
                canConnect = canConnect,
                userInfoHeader = userInfoHeader,
                statusMessage = statusMessage,
                onRefreshClick = { refreshSubscription(subscriptionInput, connectAfter = false) },
                onToggleConnection = {
                    if (isConnected) {
                        stopVpn()
                    } else if (demoMode) {
                        val server = ServerConfig(
                            id = "demo-1",
                            name = "Demo Edge",
                            group = "demo",
                            protocolMode = "DEMO",
                            host = "127.0.0.1",
                            port = 443,
                            status = "online"
                        )
                        startVpnWithConfig(subscriptionInput.trim(), server)
                    } else {
                        val user = activeUser
                        val server = activeServer
                        val check = user?.let { validateSubscription(it) }
                        if (user != null && server != null && check?.allowed == true) {
                            startVpnWithConfig(subscriptionInput.trim(), server)
                        } else {
                            refreshSubscription(subscriptionInput, connectAfter = true)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun NexoraConnectScreen(
    demoMode: Boolean,
    onDemoModeChange: (Boolean) -> Unit,
    subscriptionInput: String,
    onSubscriptionInputChange: (String) -> Unit,
    servers: List<ServerConfig>,
    selectedServer: ServerConfig?,
    allowManualSwitch: Boolean,
    onSelectServer: (ServerConfig) -> Unit,
    isConnected: Boolean,
    canConnect: Boolean,
    userInfoHeader: String,
    statusMessage: String,
    onRefreshClick: () -> Unit,
    onToggleConnection: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090F))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "NEXORA CONNECT",
                color = Color(0xFF4DA3FF),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = if (isConnected) "Conectado" else "Desconectado",
                color = if (isConnected) Color(0xFF2ECC71) else Color(0xFFB0BEC5),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(22.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF10141D)),
                border = BorderStroke(1.dp, Color(0xFF222A3A))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Modo Demo (sin VPS)",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(
                            checked = demoMode,
                            onCheckedChange = onDemoModeChange
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Link de suscripcion (Marzban) o usuario",
                        color = Color(0xFFB0BEC5),
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = subscriptionInput,
                        onValueChange = onSubscriptionInputChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color(0xFF4DA3FF),
                            focusedBorderColor = Color(0xFF4DA3FF),
                            unfocusedBorderColor = Color(0xFF2A3648),
                            focusedContainerColor = Color(0xFF161C28),
                            unfocusedContainerColor = Color(0xFF161C28)
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onRefreshClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF202533))
                    ) {
                        Text(
                            text = "Actualizar consumo y vencimiento",
                            color = Color.White
                        )
                    }

                    if (!demoMode && servers.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        if (allowManualSwitch) {
                            Text(
                                text = "Seleccionar servidor",
                                color = Color(0xFFB0BEC5),
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            servers.forEach { srv ->
                                val isSelected = srv.id.equals(selectedServer?.id, ignoreCase = true)
                                Button(
                                    onClick = { onSelectServer(srv) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF1A202C)
                                    )
                                ) {
                                    Text(
                                        text = if (isSelected) "✓ ${srv.name} (${srv.status})" else "${srv.name} (${srv.status})",
                                        color = Color.White
                                    )
                                }
                            }
                        } else if (selectedServer != null) {
                            Text(
                                text = "Servidor asignado por suscripcion: ${selectedServer.name}",
                                color = Color(0xFFB0BEC5),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = userInfoHeader,
                color = Color(0xFF69CEFF),
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(22.dp))

            Button(
                onClick = onToggleConnection,
                enabled = canConnect,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isConnected) Color(0xFFD9534F) else Color(0xFF2ECC71),
                    disabledContainerColor = Color(0xFF2A363E),
                    disabledContentColor = Color(0xFF7C858E)
                )
            ) {
                Text(
                    text = if (isConnected) "DESCONECTAR" else "CONECTAR",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = statusMessage,
                color = Color(0xFFB0BEC5),
                fontSize = 13.sp
            )
        }
    }
}
