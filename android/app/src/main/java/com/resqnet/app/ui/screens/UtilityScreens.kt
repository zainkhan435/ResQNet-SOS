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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TealPrimary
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
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "AWS Cloud Synchronization",
                subtitle = if (isOnline) "Internet Available" else "Offline (Queued Safely in Room)",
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
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AWS Serverless Endpoint", style = MaterialTheme.typography.titleMedium)
                        InfoRow("API Gateway", settings.cloudApiUrl.ifBlank { "Not configured" })
                        InfoRow("Cognito Account", if (settings.isSignedIn) settings.cognitoEmail else "Offline / Guest")
                        InfoRow("Internet Backhaul", if (isOnline) "Available" else "Offline")
                        InfoRow("Last Sync Result", lastSyncSummary)
                        if (!cloudHealthMessage.isNullOrBlank()) {
                            Text(cloudHealthMessage, style = MaterialTheme.typography.bodyMedium, color = TealPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp), color = Color.White)
                                } else {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                            }
                            OutlinedButton(
                                onClick = onCheckHealth,
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Text("Test /health", color = TealPrimary)
                            }
                        }
                        if (settings.cloudApiUrl.isBlank()) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                            ) {
                                Text("Configure AWS Endpoint in Profile", color = WarningAmber)
                            }
                        }
                    }
                }
            }

            item { SectionTitle("Report Cloud Sync Queue") }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder("Queue Empty", "Created, received, and relayed SOS reports will sync here.")
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(14.dp)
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
    authStatusMessage: String?,
    onSaveSettings: (
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        bleEnabled: Boolean,
        notificationsEnabled: Boolean,
        cloudApiUrl: String,
        cloudApiKey: String
    ) -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onToggleBle: (Boolean) -> Unit,
    onSignUpCognito: (String, String) -> Unit,
    onConfirmCognito: (String, String) -> Unit,
    onSignInCognito: (String, String) -> Unit,
    onSignOutCognito: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onGenerateSyntheticDrill: () -> Unit,
    onClearSyntheticDrills: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var displayName by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var autoForward by remember(settings.autoForwardEnabled) { mutableStateOf(settings.autoForwardEnabled) }
    var ttl by remember(settings.defaultTtl) { mutableIntStateOf(settings.defaultTtl) }
    var autoCloudSync by remember(settings.autoCloudSyncEnabled) { mutableStateOf(settings.autoCloudSyncEnabled) }
    var bleEnabled by remember(settings.bleDiscoveryEnabled) { mutableStateOf(settings.bleDiscoveryEnabled) }
    var notificationsEnabled by remember(settings.notificationsEnabled) { mutableStateOf(settings.notificationsEnabled) }
    var apiUrl by remember(settings.cloudApiUrl) { mutableStateOf(settings.cloudApiUrl) }
    var apiKey by remember(settings.cloudApiKey) { mutableStateOf(settings.cloudApiKey) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    var emailInput by remember(settings.cognitoEmail) { mutableStateOf(settings.cognitoEmail) }
    var passwordInput by remember { mutableStateOf("") }
    var confirmCodeInput by remember { mutableStateOf("") }

    val syncedCount = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val pendingCount = reports.count { it.cloudStatus != CloudSyncStatus.SYNCED_TO_AWS }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(title = "Profile & Settings", subtitle = "Device ID: ${settings.deviceId}", onBack = onBack)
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
            // 1. Device Identity & Permissions Matrix
            SectionTitle("Device & Permission Status")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("Device ID", settings.deviceId)
                    InfoRow("Wi-Fi Direct", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                    InfoRow("P2P Permissions", if (transport.hasP2pPermissions) "GRANTED" else "MISSING")
                    InfoRow("GPS Location Permission", if (transport.hasLocationPermission) "GRANTED" else "DENIED")
                    InfoRow("BLE Status", transport.bleStatusMessage)
                    InfoRow("AWS Sync", if (isOnline) "Online ($syncedCount synced, $pendingCount pending)" else "Offline ($pendingCount pending)")
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, CardBorder)) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Diagnostics", color = TealPrimary)
                        }
                        OutlinedButton(onClick = onOpenCloudSync, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, CardBorder)) {
                            Text("Cloud Sync", color = TealPrimary)
                        }
                    }
                }
            }

            // 2. Amazon Cognito Responder / Citizen Account (Optional — Offline works without login)
            SectionTitle("AWS Cognito Account (Optional)")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (settings.isSignedIn) "Signed in: ${settings.cognitoEmail}" else "Offline / Guest Mode",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusPill(
                            text = if (settings.isSignedIn) "VERIFIED" else "GUEST",
                            color = if (settings.isSignedIn) ConnectedGreen else TextSecondary
                        )
                    }
                    Text(
                        text = "Offline SOS & Wi-Fi Direct never require sign-in. Sign in when online to attach verified AWS Cognito identity to synced reports.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    if (settings.isSignedIn) {
                        OutlinedButton(
                            onClick = onSignOutCognito,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f))
                        ) {
                            Text("Sign Out", color = SosRed)
                        }
                    } else {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Email") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Password (8+ chars, Upper/Lower/Digit)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onSignInCognito(emailInput, passwordInput) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                            ) {
                                Text("Sign In")
                            }
                            OutlinedButton(
                                onClick = { onSignUpCognito(emailInput, passwordInput) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Text("Sign Up", color = TealPrimary)
                            }
                        }
                        OutlinedTextField(
                            value = confirmCodeInput,
                            onValueChange = { confirmCodeInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Email Verification Code (if signing up)") },
                            singleLine = true
                        )
                        if (confirmCodeInput.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onConfirmCognito(emailInput, confirmCodeInput) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Confirm Verification Code")
                            }
                        }
                    }

                    if (!authStatusMessage.isNullOrBlank()) {
                        Text(authStatusMessage, style = MaterialTheme.typography.bodyMedium, color = TealPrimary)
                    }
                }
            }

            // 3. Profile & Role
            SectionTitle("User Profile & Role")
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
                            if (selected) TealPrimary else CardBorder
                        )
                    ) {
                        Text(role.displayName, color = if (selected) TealPrimary else TextPrimary)
                    }
                }
            }

            // 4. Wi-Fi Direct, BLE, Relay & Notifications
            SectionTitle("Radio, Multi-Hop Relay & Notifications")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Multi-Hop A → B → C Relay", style = MaterialTheme.typography.titleMedium)
                            Text("Forwards unseen non-expired SOS/ACK within hop limit", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(checked = autoForward, onCheckedChange = { autoForward = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Max Hop TTL (0..${ProtocolConstants.MAX_TTL}): $ttl", style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (ttl > 0) ttl-- }) { Text("-") }
                            OutlinedButton(onClick = { if (ttl < ProtocolConstants.MAX_TTL) ttl++ }) { Text("+") }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("BLE Discovery Radar", style = MaterialTheme.typography.titleMedium)
                            Text("Optional Bluetooth LE peer radar alongside Wi-Fi Direct", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(checked = bleEnabled, onCheckedChange = {
                            bleEnabled = it
                            onToggleBle(it)
                        })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SOS Alert Notifications", style = MaterialTheme.typography.titleMedium)
                            Text("High-priority alerts when SOS arrives offline", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        Switch(checked = notificationsEnabled, onCheckedChange = { notificationsEnabled = it })
                    }
                }
            }

            // 5. AWS Cloud Sync Endpoint
            SectionTitle("AWS Cloud Endpoint")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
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
                    onSaveSettings(displayName, autoForward, ttl, autoCloudSync, bleEnabled, notificationsEnabled, apiUrl, apiKey)
                    savedBanner = "Settings saved."
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Save All Settings")
            }

            if (savedBanner != null) {
                Text(savedBanner!!, color = ConnectedGreen, style = MaterialTheme.typography.bodyMedium)
            }

            SectionTitle("Verification & Diagnostics")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onGenerateSyntheticDrill,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                ) {
                    Text("Add Drill SOS", color = WarningAmber)
                }
                OutlinedButton(
                    onClick = onClearSyntheticDrills,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Text("Clear Drills")
                }
            }

            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealPrimary)
                Spacer(Modifier.width(8.dp))
                Text("App Info & Topology Notice", color = TealPrimary)
            }
        }
    }
}

@Composable
fun AppInfoScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = AppBackground,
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
                title = "ResQNet v1.1 (Multi-Hop & 7 AWS Services)",
                body = "Offline Emergency SOS Communication System built with Kotlin, Jetpack Compose, Room DB v3, Wi-Fi Direct + TCP Port 8888, optional BLE Radar, WorkManager, and 7 AWS services (API Gateway, Lambda, DynamoDB, S3, SNS, Cognito, CloudWatch)."
            )
            InfoCard(
                title = "Supported Multi-Hop Topology (Honest Notice)",
                body = "Standard unrooted Android WifiP2pManager creates a Wi-Fi Direct group (1 Group Owner + connected Group Clients) and supports sequential connections across sessions. ResQNet relays Device A → Device B → Device C via an active intermediate Group Owner or via store-and-forward bridging when devices reconnect—always bounded by TTL, expiration, and UUID deduplication, and never falsely claiming delivery without a viable path."
            )
            InfoCard(
                title = "Emergency Notice",
                body = "ResQNet complements—and never replaces—official public emergency services (112 / 911 / 999) when cellular networks are reachable."
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
