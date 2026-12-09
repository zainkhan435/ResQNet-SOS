package com.resqnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.BatteryChargingFull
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.PrimaryGradient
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
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "AWS Cloud Sync",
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
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AWS Serverless Endpoint", style = MaterialTheme.typography.titleMedium)
                        InfoRow("API Gateway", settings.cloudApiUrl.ifBlank { "Not configured" })
                        InfoRow("Cognito User", if (settings.isSignedIn) settings.cognitoEmail else "Offline / Guest")
                        InfoRow("Internet Backhaul", if (isOnline) "Available" else "Offline")
                        InfoRow("Last Sync Result", lastSyncSummary)
                        if (!cloudHealthMessage.isNullOrBlank()) {
                            Text(cloudHealthMessage, style = MaterialTheme.typography.bodyMedium, color = BrandIndigo)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(12.dp)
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
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Test /health", color = BrandIndigo)
                            }
                        }
                        if (settings.cloudApiUrl.isBlank()) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Configure AWS Endpoint in Profile", color = WarningAmber)
                            }
                        }
                    }
                }
            }

            item { SectionTitle("Cloud Sync Queue") }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder("Queue Empty", "Created, received, and relayed SOS reports will sync here.")
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        shape = RoundedCornerShape(16.dp)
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
        bleReceiveAlerts: Boolean,
        autoConnectOnBeacon: Boolean,
        cloudApiUrl: String,
        cloudApiKey: String
    ) -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onToggleBle: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit,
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
    var bleReceiveAlerts by remember(settings.bleReceiveAlertsEnabled) { mutableStateOf(settings.bleReceiveAlertsEnabled) }
    var autoConnectBeacon by remember(settings.autoConnectOnBeaconEnabled) { mutableStateOf(settings.autoConnectOnBeaconEnabled) }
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
            // 1. Device Identity, Permissions & Background Survival
            SectionTitle("Device & System Permissions")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("Device ID", settings.deviceId)
                    InfoRow("Wi-Fi Direct", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                    InfoRow("P2P Permissions", if (transport.hasP2pPermissions) "GRANTED" else "MISSING")
                    InfoRow("BLE Permissions", if (transport.hasBlePermissions) "GRANTED" else "MISSING")
                    InfoRow("Notification Permission", if (transport.hasNotificationPermission) "GRANTED" else "MISSING")
                    InfoRow("GPS Location Permission", if (transport.hasLocationPermission) "GRANTED" else "DENIED")
                    InfoRow(
                        "Battery Optimization",
                        if (transport.isBatteryOptimizationIgnored) "UNRESTRICTED" else "OPTIMIZED (may limit screen-off scan)"
                    )
                    InfoRow("AWS Sync", if (isOnline) "Online ($syncedCount synced, $pendingCount pending)" else "Offline ($pendingCount pending)")

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(6.dp))
                            Text("Diagnostics", color = BrandIndigo)
                        }
                        OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(4.dp))
                            Text("Battery", color = BrandIndigo)
                        }
                    }
                }
            }

            // 2. AWS Cognito Account (Optional)
            SectionTitle("AWS Cognito Account (Optional)")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = BrandIndigo)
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
                        text = "Offline SOS, BLE alerts & Wi-Fi Direct work with no sign-in. Sign in online to link AWS Cognito responder identity.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    if (settings.isSignedIn) {
                        OutlinedButton(
                            onClick = onSignOutCognito,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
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
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Sign In")
                            }
                            OutlinedButton(
                                onClick = { onSignUpCognito(emailInput, passwordInput) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Sign Up", color = BrandIndigo)
                            }
                        }
                        OutlinedTextField(
                            value = confirmCodeInput,
                            onValueChange = { confirmCodeInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Verification Code (if signing up)") },
                            singleLine = true
                        )
                        if (confirmCodeInput.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onConfirmCognito(emailInput, confirmCodeInput) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Confirm Verification Code", color = BrandIndigo)
                            }
                        }
                    }

                    if (!authStatusMessage.isNullOrBlank()) {
                        Text(authStatusMessage, style = MaterialTheme.typography.bodyMedium, color = BrandIndigo)
                    }
                }
            }

            // 3. Profile & Role
            SectionTitle("User Profile & Active Role")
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
                            if (selected) BrandIndigo else CardBorder
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(role.displayName, color = if (selected) BrandIndigo else TextPrimary)
                    }
                }
            }

            // 4. BLE Emergency Receiving, Notifications & Relay Preferences
            SectionTitle("BLE Alerts, Receiving & Multi-Hop Relay")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingSwitchRow(
                        title = "BLE Discovery & Emergency Beacon",
                        subtitle = "Continuously monitors nearby SOS beacons & broadcasts when SOS active",
                        checked = bleEnabled,
                        onCheckedChange = {
                            bleEnabled = it
                            onToggleBle(it)
                        }
                    )
                    SettingSwitchRow(
                        title = "Auto-Alert on Nearby Emergencies",
                        subtitle = "Shows high-priority alert notification even before opening Nearby Devices",
                        checked = bleReceiveAlerts,
                        onCheckedChange = { bleReceiveAlerts = it }
                    )
                    SettingSwitchRow(
                        title = "Auto-Connect P2P on Detection",
                        subtitle = "Automatically scans & connects Wi-Fi Direct peers to pull complete SOS",
                        checked = autoConnectBeacon,
                        onCheckedChange = { autoConnectBeacon = it }
                    )
                    SettingSwitchRow(
                        title = "Emergency Sound & Vibration",
                        subtitle = "Plays urgent alarm audio and vibration for incoming SOS alerts",
                        checked = notificationsEnabled,
                        onCheckedChange = { notificationsEnabled = it }
                    )
                    SettingSwitchRow(
                        title = "Multi-Hop A → B → C Relay",
                        subtitle = "Forwards unseen non-expired SOS/ACK within hop TTL limit",
                        checked = autoForward,
                        onCheckedChange = { autoForward = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Max Hop TTL (0..${ProtocolConstants.MAX_TTL}): $ttl", style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (ttl > 0) ttl-- }, shape = RoundedCornerShape(10.dp)) { Text("-") }
                            OutlinedButton(onClick = { if (ttl < ProtocolConstants.MAX_TTL) ttl++ }, shape = RoundedCornerShape(10.dp)) { Text("+") }
                        }
                    }
                }
            }

            // 5. AWS Cloud Sync Endpoint
            SectionTitle("AWS Cloud Synchronization")
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingSwitchRow(
                        title = "Auto-Sync When Online",
                        subtitle = "Uploads queued reports & S3 photos automatically when internet returns",
                        checked = autoCloudSync,
                        onCheckedChange = { autoCloudSync = it }
                    )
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
                    OutlinedButton(onClick = onOpenCloudSync, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("Open Cloud Sync Queue & Health Check", color = BrandIndigo)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PrimaryGradient)
                    .clickable {
                        onSaveSettings(
                            displayName,
                            autoForward,
                            ttl,
                            autoCloudSync,
                            bleEnabled,
                            notificationsEnabled,
                            bleReceiveAlerts,
                            autoConnectBeacon,
                            apiUrl,
                            apiKey
                        )
                        savedBanner = "Profile & emergency preferences saved."
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Save All Preferences", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            if (savedBanner != null) {
                Text(savedBanner!!, color = ConnectedGreen, style = MaterialTheme.typography.bodyMedium)
            }

            SectionTitle("Training & Info")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onGenerateSyntheticDrill,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Add Drill SOS", color = WarningAmber)
                }
                OutlinedButton(
                    onClick = onClearSyntheticDrills,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear Drills")
                }
            }

            OutlinedButton(
                onClick = onOpenAppInfo,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = BrandIndigo)
                Spacer(Modifier.width(8.dp))
                Text("Architecture, BLE Limits & About ResQNet", color = BrandIndigo)
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
                title = "ResQNet — Offline Emergency SOS & 7-Service AWS Cloud",
                body = "Built with Kotlin, Jetpack Compose, Room DB v4, BLE Emergency Beacons, Wi-Fi Direct + TCP Port 8888, WorkManager, and 7 AWS services (API Gateway, Lambda, DynamoDB, S3, SNS, Cognito, CloudWatch)."
            )
            InfoCard(
                title = "BLE Detection vs Wi-Fi Direct Full Transfer",
                body = "BLE emergency beacons advertise a compact 18-byte non-PII alert payload (category, priority, TTL, beacon tag hash) so nearby ResQNet phones trigger an emergency alert notification automatically with zero Bluetooth pairing. Downloading the complete text/GPS SOS payload uses Wi-Fi Direct + TCP; stock Android may display a one-tap system invitation dialog on the first Wi-Fi Direct link."
            )
            InfoCard(
                title = "Background / Screen-Off Limitations",
                body = "While ResQNet's foreground monitor service runs, filtered BLE scanning works with the screen off. However, if a user force-stops the app in Android Settings or aggressive OEM battery savers kill background services, OS restrictions prevent background scanning until reopened. Whitelist battery optimization in Profile & Settings for best resilience."
            )
            InfoCard(
                title = "Multi-Hop Topology Notice",
                body = "Delivery across Device A → Device B → Device C requires participating ResQNet devices and a viable radio/store-and-forward path. Bounded by TTL, 24h expiration, and UUID deduplication."
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
