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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingConfig: VpnServerConfig? = null
    private var onPermissionResult: ((Boolean) -> Unit)? = null
    private var externalConnectedState by mutableStateOf(false)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val config = pendingConfig
        val granted = result.resultCode == Activity.RESULT_OK
        pendingConfig = null
        if (granted && config != null) {
            NexoraVpnControls.start(this, config)
        }
        onPermissionResult?.invoke(granted)
        onPermissionResult = null
    }

    override fun onResume() {
        super.onResume()
        val cachePrefs = getSharedPreferences("nexora_ui_cache", Context.MODE_PRIVATE)
        externalConnectedState = cachePrefs.getBoolean("vpn_active", false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialConfig = VpnConfigPrefs.read(this)
        val cachePrefs = getSharedPreferences("nexora_ui_cache", Context.MODE_PRIVATE)
        externalConnectedState = cachePrefs.getBoolean("vpn_active", false)

        setContent {
            val darkScheme = darkColorScheme(
                primary = Color(0xFF2ECC71),
                background = Color(0xFF0A0D12),
                surface = Color(0xFF161B24)
            )

            MaterialTheme(colorScheme = darkScheme) {
                val scope = rememberCoroutineScope()

                var config by remember { mutableStateOf(initialConfig) }
                var demoMode by remember { mutableStateOf(initialConfig.serverHost.isBlank()) }
                var subInput by remember { mutableStateOf(initialConfig.subUrl.ifBlank { "K5432" }) }
                var isConnected by remember { mutableStateOf(externalConnectedState) }
                var statusNote by remember {
                    mutableStateOf(
                        cachePrefs.getString("status_note", "Configuracion cargada")
                            ?: "Configuracion cargada"
                    )
                }
                var expiryText by remember {
                    mutableStateOf(
                        cachePrefs.getString("expiry_text", "2027-01-31") ?: "2027-01-31"
                    )
                }
                var usageText by remember {
                    mutableStateOf(cachePrefs.getString("usage_text", "--") ?: "--")
                }

                LaunchedEffect(externalConnectedState) {
                    isConnected = externalConnectedState
                }

                fun saveCache(
                    expiry: String,
                    usage: String,
                    note: String,
                    active: Boolean = isConnected
                ) {
                    externalConnectedState = active
                    cachePrefs.edit()
                        .putString("expiry_text", expiry)
                        .putString("usage_text", usage)
                        .putString("status_note", note)
                        .putBoolean("vpn_active", active)
                        .apply()
                }

                val hasRealHost = config.serverHost.isNotBlank() &&
                    !config.serverHost.equals("TU_IP_VPS_B5", ignoreCase = true) &&
                    !config.serverHost.contains("TU_IP_VPS", ignoreCase = true)

                val displayHost = when {
                    demoMode -> "127.0.0.1:443"
                    hasRealHost -> "${config.serverHost}:${config.serverPort.takeIf { it > 0 } ?: 443}"
                    else -> "Sin host asignado"
                }

                val displayServer = when {
                    demoMode -> "Demo Edge"
                    hasRealHost -> config.serverName.ifBlank { "Nodo VPS" }
                    else -> "Sin servidor asignado"
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0D12))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "NEXORA CONNECT",
                        color = Color(0xFF4DA3FF),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isConnected) "Conectado" else "Desconectado",
                        color = if (isConnected) Color(0xFF2ECC71) else Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B24)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Modo Demo (sin VPS)", color = Color.White)
                                Switch(
                                    checked = demoMode,
                                    onCheckedChange = { enabled ->
                                        demoMode = enabled
                                        statusNote = if (enabled) {
                                            "Configuracion demo cargada"
                                        } else {
                                            "Suscripcion validada (v1)"
                                        }
                                        saveCache(expiryText, usageText, statusNote)
                                    }
                                )
                            }

                            Text(
                                text = "Link de suscripcion (Marzban) o usuario",
                                color = Color(0xFF81C2F1),
                                style = MaterialTheme.typography.bodySmall
                            )

                            OutlinedTextField(
                                value = subInput,
                                onValueChange = { subInput = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    val trimmed = subInput.trim()
                                    val looksLikePlaceholder =
                                        trimmed.isBlank() || trimmed.equals("K5432", ignoreCase = true)

                                    if (!demoMode && looksLikePlaceholder) {
                                        statusNote = "Ingresa un link http(s) o nodo (vless://, trojan://...)"
                                        saveCache(expiryText, usageText, statusNote)
                                        return@Button
                                    }

                                    scope.launch {
                                        statusNote = "Consultando suscripcion..."
                                        val result = SubscriptionParser.fetchAndParse(trimmed, config)
                                        val parsedRealHost = result.serverHost.isNotBlank() &&
                                            !result.serverHost.equals("TU_IP_VPS_B5", ignoreCase = true) &&
                                            !result.serverHost.contains("TU_IP_VPS", ignoreCase = true)

                                        if (!demoMode && !parsedRealHost) {
                                            demoMode = false
                                        }

                                        val updated = config.copy(
                                            subUrl = if (trimmed.isNotBlank()) trimmed else config.subUrl,
                                            serverName = if (demoMode) "Demo Edge" else result.serverName,
                                            serverHost = if (demoMode) "" else result.serverHost,
                                            serverPort = if (demoMode) 443 else result.serverPort
                                        )
                                        VpnConfigPrefs.write(this@MainActivity, updated)
                                        config = updated
                                        expiryText = if (demoMode) "2027-01-31" else result.expiryText
                                        usageText = if (demoMode) "Ilimitado (Demo)" else result.usageText
                                        statusNote = if (demoMode) {
                                            "Configuracion demo cargada"
                                        } else {
                                            result.statusNote
                                        }
                                        saveCache(expiryText, usageText, statusNote)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF252C3A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Actualizar consumo y vencimiento", color = Color.White)
                            }

                            if (!demoMode) {
                                Text(
                                    text = "Servidor asignado por suscripcion: $displayServer",
                                    color = Color(0xFF81C2F1),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (demoMode) {
                            "Modo Demo | $displayServer ($displayHost) | Vence: $expiryText"
                        } else if (hasRealHost) {
                            "${subInput.ifBlank { "K5432" }} | $displayServer ($displayHost) | Vence: $expiryText"
                        } else {
                            "Sin servidor asignado | Carga un link de suscripcion"
                        },
                        color = Color(0xFFAAABFF),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            if (isConnected) {
                                NexoraVpnControls.stop(this@MainActivity)
                                isConnected = false
                                statusNote = "VPN detenida"
                                saveCache(expiryText, usageText, statusNote, active = false)
                            } else {
                                val trimmed = subInput.trim()
                                val looksLikePlaceholder =
                                    trimmed.isBlank() || trimmed.equals("K5432", ignoreCase = true)

                                if (!demoMode && looksLikePlaceholder && !hasRealHost) {
                                    statusNote = "Carga una suscripcion o activa Modo Demo"
                                    saveCache(expiryText, usageText, statusNote, active = false)
                                    return@Button
                                }

                                val updated = config.copy(
                                    subUrl = if (trimmed.isNotBlank()) trimmed else config.subUrl,
                                    serverHost = if (demoMode) "" else config.serverHost
                                )
                                VpnConfigPrefs.write(this@MainActivity, updated)
                                config = updated
                                requestStartVpn(updated) { granted ->
                                    if (granted) {
                                        isConnected = true
                                        statusNote = if (demoMode) {
                                            "Modo Demo activo"
                                        } else {
                                            "Iniciando tunel VPN..."
                                        }
                                    } else {
                                        isConnected = false
                                        statusNote = "Permiso VPN cancelado"
                                    }
                                    saveCache(expiryText, usageText, statusNote, active = granted)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isConnected) Color(0xFFD9534F) else Color(0xFF2ECC71)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = if (isConnected) "DESCONECTAR" else "CONECTAR",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = statusNote,
                        color = Color(0xFFB0C2D1),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Consumo: $usageText",
                        color = Color(0xFF8D99AE),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    private fun requestStartVpn(config: VpnServerConfig, onResult: (Boolean) -> Unit) {
        val prepareIntent: Intent? = VpnService.prepare(this)
        if (prepareIntent != null) {
            pendingConfig = config
            onPermissionResult = onResult
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            NexoraVpnControls.start(this, config)
            onResult(true)
        }
    }
}
