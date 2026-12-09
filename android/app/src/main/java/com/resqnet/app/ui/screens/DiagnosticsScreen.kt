package com.resqnet.app.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.WifiDirectManager
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TealPrimary
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

fun openWifiSettingsPanel(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent(Settings.Panel.ACTION_WIFI)
    } else {
        Intent(Settings.ACTION_WIFI_SETTINGS)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

fun openLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

@Composable
fun DiagnosticsScreen(
    settings: UserSettings,
    transport: MeshTransportState,
    isInternetAvailable: Boolean,
    reports: List<SosEntity>,
    onRefreshEnvironment: () -> Unit,
    onRetryDiscovery: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshEnvironment()
    }

    val pendingCount = reports.count { it.cloudStatus == CloudSyncStatus.PENDING }
    val syncedCount = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val failedCount = reports.count { it.cloudStatus == CloudSyncStatus.FAILED }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Connectivity Diagnostics",
                subtitle = "Offline Radio, BLE, Room DB v3 & AWS Health",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            onRefreshEnvironment()
                            onRetryDiscovery()
                        },
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Run Checks & Scan")
                    }
                    OutlinedButton(
                        onClick = {
                            val missing = WifiDirectManager.missingRecommendedPermissions(context)
                            if (missing.isNotEmpty()) {
                                permLauncher.launch(missing.toTypedArray())
                            } else {
                                onRefreshEnvironment()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = TealPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("Permissions", color = TealPrimary)
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle("Hardware & System Checks")
                        DiagRow(
                            label = "Wi-Fi Adapter",
                            value = if (transport.isWifiAdapterEnabled) "ENABLED" else "DISABLED",
                            color = if (transport.isWifiAdapterEnabled) ConnectedGreen else SosRed
                        )
                        DiagRow(
                            label = "Wi-Fi Direct Hardware",
                            value = if (transport.isP2pHardwareSupported) "SUPPORTED" else "UNSUPPORTED",
                            color = if (transport.isP2pHardwareSupported) ConnectedGreen else SosRed
                        )
                        DiagRow(
                            label = "P2P Required Permission",
                            value = if (transport.hasP2pPermissions) "GRANTED" else "MISSING",
                            color = if (transport.hasP2pPermissions) ConnectedGreen else SosRed
                        )
                        DiagRow(
                            label = "Location Permission (GPS)",
                            value = if (transport.hasLocationPermission) "GRANTED" else "DENIED",
                            color = if (transport.hasLocationPermission) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "System Location Service",
                            value = if (transport.isLocationServiceEnabled) "ON" else "OFF",
                            color = if (transport.isLocationServiceEnabled) ConnectedGreen else WarningAmber
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { openWifiSettingsPanel(context) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, tint = TealPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Wi-Fi Settings", color = TealPrimary)
                            }
                            OutlinedButton(
                                onClick = { openLocationSettings(context) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = TealPrimary)
                                Spacer(Modifier.width(6.dp))
                                Text("Location Settings", color = TealPrimary)
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Wi-Fi Direct, BLE, TCP & Database")
                        DiagRow(
                            label = "P2P Channel Initialized",
                            value = if (transport.isP2pChannelInitialized) "READY" else "NOT READY",
                            color = if (transport.isP2pChannelInitialized) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "Discovery Status",
                            value = transport.discoveryStatus.name,
                            color = when (transport.discoveryStatus.name) {
                                "ACTIVE", "SCANNING" -> TealPrimary
                                "FAILED" -> SosRed
                                else -> TextSecondary
                            }
                        )
                        DiagRow(
                            label = "Discovered Wi-Fi Direct Peers",
                            value = "${transport.discoveredPeers.size}",
                            color = if (transport.discoveredPeers.isNotEmpty()) ConnectedGreen else TextPrimary
                        )
                        DiagRow(
                            label = "BLE Radar Beacons",
                            value = "${transport.blePeers.size} (${if (transport.isBluetoothEnabled) "BT ON" else "BT OFF"})",
                            color = if (transport.blePeers.isNotEmpty()) ConnectedGreen else TextSecondary
                        )
                        DiagRow(
                            label = "Group Connection Status",
                            value = if (transport.isGroupFormed) "${transport.role.name} (${transport.groupOwnerIp ?: ""})" else "NOT CONNECTED",
                            color = if (transport.isGroupFormed) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "TCP Port 8888 Status",
                            value = when {
                                transport.tcpConnectedPeers.isNotEmpty() -> "CONNECTED (${transport.tcpConnectedPeers.size} socket)"
                                transport.tcpServerListening -> "SERVER LISTENING"
                                else -> "IDLE"
                            },
                            color = if (transport.tcpConnectedPeers.isNotEmpty()) ConnectedGreen else TealPrimary
                        )
                        DiagRow(
                            label = "Foreground Mesh Service",
                            value = if (transport.foregroundServiceRunning) "ACTIVE" else "STANDBY",
                            color = if (transport.foregroundServiceRunning) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "Room Database (v3)",
                            value = "READY (${reports.size} records)",
                            color = ConnectedGreen
                        )
                        DiagRow(
                            label = "AWS Internet Backhaul",
                            value = if (isInternetAvailable) "REACHABLE" else "OFFLINE",
                            color = if (isInternetAvailable) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "AWS Endpoint Configured",
                            value = if (settings.cloudApiUrl.isNotBlank()) "YES" else "NO",
                            color = if (settings.cloudApiUrl.isNotBlank()) ConnectedGreen else WarningAmber
                        )
                        DiagRow(
                            label = "Cloud Queue Counts",
                            value = "P:$pendingCount • S:$syncedCount • F:$failedCount",
                            color = TextPrimary
                        )
                        if (!transport.lastError.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Last Error: ${transport.lastError}",
                                color = SosRed,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            item { SectionTitle("Recent P2P Diagnostic Logs (Sanitized)") }

            if (transport.diagnosticLogs.isEmpty()) {
                item {
                    Text(
                        text = "No diagnostic log lines recorded yet. Tap Run Checks & Scan above.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                items(transport.diagnosticLogs.reversed()) { logLine ->
                    Text(
                        text = logLine,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        StatusPill(text = value, color = color)
    }
}
