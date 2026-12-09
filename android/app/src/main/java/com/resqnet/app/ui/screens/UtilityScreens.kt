package com.resqnet.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.colorForCloudStatus
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.NavyBackground
import com.resqnet.app.ui.theme.NavyBorder
import com.resqnet.app.ui.theme.NavySurface
import com.resqnet.app.ui.theme.ResponderSky
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun CloudSyncStatusScreen(
    isOnline: Boolean,
    isSyncing: Boolean,
    settings: UserSettings,
    reports: List<SosEntity>,
    lastSyncSummary: String,
    cloudHealthMessage: String?,
    onSyncNow: () -> Unit,
    onCheckHealth: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    val pendingCount = reports.count { it.cloudStatus == CloudSyncStatus.PENDING }
    val syncedCount = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val failedCount = reports.count { it.cloudStatus == CloudSyncStatus.FAILED }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "AWS Cloud Synchronization",
                subtitle = if (isOnline) "Internet Reachable" else "Offline (Queued Safely in Room)",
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
                    StatTile("Pending", pendingCount.toString(), WarningAmber, Modifier.weight(1f))
                    StatTile("Synced AWS", syncedCount.toString(), ConnectedGreen, Modifier.weight(1f))
                    StatTile("Failed", failedCount.toString(), SosRed, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavySurface),
                    border = BorderStroke(1.dp, NavyBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AWS Serverless Endpoint", style = MaterialTheme.typography.titleMedium)
                        InfoRow(
                            "API Gateway",
                            settings.cloudApiUrl.ifBlank { "Not configured (Settings)" }
                        )
                        InfoRow("Internet Backhaul", if (isOnline) "Available" else "Offline")
                        InfoRow("Last Sync Result", lastSyncSummary)
                        if (!cloudHealthMessage.isNullOrBlank()) {
                            Text(cloudHealthMessage, style = MaterialTheme.typography.bodyMedium, color = ResponderSky)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp))
                                } else {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                            }
                            OutlinedButton(
                                onClick = onCheckHealth,
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, NavyBorder)
                            ) {
                                Text("Test /health")
                            }
                        }
                        if (settings.cloudApiUrl.isBlank()) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                            ) {
                                Text("Configure AWS API URL & Key in Settings", color = WarningAmber)
                            }
                        }
                    }
                }
            }

            item { SectionTitle("Report Cloud Sync Queue") }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder("Queue Empty", "Created or received SOS alerts will appear here.")
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavySurface),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${report.category.label} • ${report.id.take(10)}", style = MaterialTheme.typography.titleMedium)
                                StatusPill(report.cloudStatus.displayLabel, colorForCloudStatus(report.cloudStatus))
                            }
                            if (!report.cloudError.isNullOrBlank()) {
                                Text("Last Error: ${report.cloudError}", style = MaterialTheme.typography.bodyMedium, color = SosRed)
                            }
                            Text(
                                "Peer State: ${report.localStatus.displayLabel} • Retries: ${report.cloudRetryCount}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    transport: MeshTransportState,
    isOnline: Boolean,
    reports: List<SosEntity>,
    onSaveSettings: (
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        cloudApiUrl: String,
        cloudApiKey: String
    ) -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onGenerateSyntheticDrill: () -> Unit,
    onClearSyntheticDrills: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onBack: () -> Unit
) {
    var displayName by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var autoForward by remember(settings.autoForwardEnabled) { mutableStateOf(settings.autoForwardEnabled) }
    var ttl by remember(settings.defaultTtl) { mutableIntStateOf(settings.defaultTtl) }
    var autoCloudSync by remember(settings.autoCloudSyncEnabled) { mutableStateOf(settings.autoCloudSyncEnabled) }
    var apiUrl by remember(settings.cloudApiUrl) { mutableStateOf(settings.cloudApiUrl) }
    var apiKey by remember(settings.cloudApiKey) { mutableStateOf(settings.cloudApiKey) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    val syncedCount = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val pendingCount = reports.count { it.cloudStatus != CloudSyncStatus.SYNCED_TO_AWS }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(title = "Settings & Diagnostics", subtitle = "Device ID: ${settings.deviceId}", onBack = onBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle("Device & Permission Status")
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("Device ID", settings.deviceId)
                    InfoRow("Wi-Fi Radio", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                    InfoRow("P2P Permission", if (transport.hasP2pPermissions) "GRANTED" else "MISSING")
                    InfoRow("Location Permission", if (transport.hasLocationPermission) "GRANTED" else "DENIED")
                    InfoRow("AWS Sync Status", if (isOnline) "Online ($syncedCount synced, $pendingCount pending)" else "Offline ($pendingCount pending)")
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, NavyBorder)) {
                            Icon(Icons.Default.BugReport, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Diagnostics")
                        }
                        OutlinedButton(onClick = onOpenCloudSync, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, NavyBorder)) {
                            Text("Cloud Sync")
                        }
                    }
                }
            }

            SectionTitle("Identity & Active Role")
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(64) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Device Callsign / Name") },
                singleLine = true
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                UserRole.entries.forEach { role ->
                    val selected = settings.role == role
                    OutlinedButton(
                        onClick = { onSwitchRole(role) },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) ConnectedGreen else NavyBorder
                        )
                    ) {
                        Text(role.displayName, color = if (selected) ConnectedGreen else TextPrimary)
                    }
                }
            }

            SectionTitle("Store-and-Forward Relay")
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Controlled Relay (TTL-bounded)", style = MaterialTheme.typography.titleMedium)
                            Text("Forwards unseen SOS/ACK to newly connected Wi-Fi Direct peers", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(checked = autoForward, onCheckedChange = { autoForward = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hop Limit TTL (0..${ProtocolConstants.MAX_TTL}): $ttl", style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (ttl > 0) ttl-- }) { Text("-") }
                            OutlinedButton(onClick = { if (ttl < ProtocolConstants.MAX_TTL) ttl++ }) { Text("+") }
                        }
                    }
                }
            }

            SectionTitle("AWS Cloud Synchronization")
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-sync when internet returns", style = MaterialTheme.typography.titleMedium)
                        Switch(checked = autoCloudSync, onCheckedChange = { autoCloudSync = it })
                    }
                    OutlinedTextField(
                        value = apiUrl,
                        onValueChange = { apiUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("API Gateway Base URL (https://.../v1)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("x-api-key") },
                        singleLine = true
                    )
                }
            }

            Button(
                onClick = {
                    onSaveSettings(displayName, autoForward, ttl, autoCloudSync, apiUrl, apiKey)
                    savedBanner = "Settings saved."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save Settings")
            }

            if (savedBanner != null) {
                Text(savedBanner!!, color = ConnectedGreen, style = MaterialTheme.typography.bodyMedium)
            }

            SectionTitle("Verification Tools")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onGenerateSyntheticDrill,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                ) {
                    Text("Add Synthetic Drill", color = WarningAmber)
                }
                OutlinedButton(
                    onClick = onClearSyntheticDrills,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, NavyBorder)
                ) {
                    Text("Clear Drills")
                }
            }

            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, NavyBorder)
            ) {
                Icon(Icons.Default.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Application Information & Topology")
            }
        }
    }
}

@Composable
fun AppInfoScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = NavyBackground,
        topBar = { ResQNetTopBar(title = "About ResQNet", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InfoCard(
                title = "ResQNet v1.0.0 (Protocol v1)",
                body = "Offline Emergency SOS Communication System built with Kotlin, Jetpack Compose, Room Database, Android Wi-Fi Direct (WifiP2pManager), bidirectional NDJSON TCP sockets on port 8888, WorkManager, and AWS serverless infrastructure."
            )
            InfoCard(
                title = "Supported Offline Topology (Direct P2P + Store-and-Forward)",
                body = "Standard unrooted Android WifiP2pManager creates a direct single-group star topology (1 Group Owner at 192.168.49.1 + Group Client(s)). ResQNet reliably delivers messages directly inside the active P2P group and performs controlled, TTL-bounded store-and-forward when connecting sequentially to new peers—without claiming simultaneous multi-group mesh radio routing."
            )
            InfoCard(
                title = "Emergency & Safety Notice",
                body = "ResQNet complements—and never replaces—official public emergency services (e.g., 112 / 911 / 999) whenever cellular coverage is available."
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
