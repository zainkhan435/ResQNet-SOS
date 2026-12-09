package com.resqnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.resqnet.app.ui.components.SoftCard
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.colorForCloudStatus
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.InkNavy
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextMuted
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Pending", pendingCount.toString(), WarningAmber, Modifier.weight(1f))
                    StatTile("Synced", syncedCount.toString(), ConnectedGreen, Modifier.weight(1f))
                    StatTile("Failed", failedCount.toString(), SosRed, Modifier.weight(1f))
                }
            }

            item {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Serverless Endpoint", style = MaterialTheme.typography.titleMedium)
                        InfoRow("API Gateway", settings.cloudApiUrl.ifBlank { "Not configured" })
                        InfoRow("Cognito Account", if (settings.isSignedIn) settings.cognitoEmail else "Guest / Offline")
                        InfoRow("Internet Backhaul", if (isOnline) "Available" else "Offline")
                        InfoRow("Last Result", lastSyncSummary)
                        if (!cloudHealthMessage.isNullOrBlank()) {
                            Text(cloudHealthMessage, style = MaterialTheme.typography.bodyMedium, color = BrandIndigo)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !isSyncing,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                if (isSyncing) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp), color = Color.White)
                                } else {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                            }
                            OutlinedButton(
                                onClick = onCheckHealth,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Test /health", color = BrandIndigo)
                            }
                        }
                        if (settings.cloudApiUrl.isBlank()) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Configure AWS URL in Profile", color = WarningAmber)
                            }
                        }
                    }
                }
            }

            item { SectionTitle("Sync Queue") }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder("Queue Empty", "Created, received, and relayed SOS reports will sync here.")
                }
            } else {
                items(reports, key = { it.id }) { report ->
                    SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 16) {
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
                                Text("Error: ${report.cloudError}", style = MaterialTheme.typography.bodyMedium, color = SosRed)
                            }
                            Text(
                                "Peer: ${report.localStatus.displayLabel} • Retries: ${report.cloudRetryCount}",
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

    var showCognitoEditor by remember { mutableStateOf(false) }
    var showEndpointEditor by remember { mutableStateOf(false) }
    var emailInput by remember(settings.cognitoEmail) { mutableStateOf(settings.cognitoEmail) }
    var passwordInput by remember { mutableStateOf("") }
    var confirmCodeInput by remember { mutableStateOf("") }

    val syncedCount = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val pendingCount = reports.count { it.cloudStatus != CloudSyncStatus.SYNCED_TO_AWS }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ResQNetTopBar(title = "Profile", subtitle = "Preferences, Permissions & Cloud", onBack = onBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Clean Profile Identity Card
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(PrimaryGradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(settings.displayName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text("ID: ${settings.deviceId}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                        StatusPill(
                            text = if (settings.isSignedIn) "VERIFIED" else "OFFLINE READY",
                            color = if (settings.isSignedIn) ConnectedGreen else BrandIndigo
                        )
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(64) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Device Callsign / Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        UserRole.entries.forEach { role ->
                            val selected = settings.role == role
                            Surface(
                                color = if (selected) InkNavy else SubtleSurface,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onSwitchRole(role) }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = role.displayName,
                                        color = if (selected) Color.White else TextSecondary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Clean BLE, Emergency Receiving & Relay Toggles
            SectionTitle("Alerts & Relay Preferences")
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingSwitchRow(
                        title = "BLE Auto-Alert Beacon",
                        subtitle = "Monitor nearby SOS beacons & broadcast when triggered",
                        checked = bleEnabled,
                        onCheckedChange = {
                            bleEnabled = it
                            onToggleBle(it)
                        }
                    )
                    HorizontalDivider(color = CardBorder)
                    SettingSwitchRow(
                        title = "Instant Emergency Notifications",
                        subtitle = "Ring/vibrate immediately on nearby beacon detection",
                        checked = bleReceiveAlerts && notificationsEnabled,
                        onCheckedChange = {
                            bleReceiveAlerts = it
                            notificationsEnabled = it
                        }
                    )
                    HorizontalDivider(color = CardBorder)
                    SettingSwitchRow(
                        title = "Auto-Connect P2P on Detection",
                        subtitle = "Automatically retrieve complete SOS when peer appears",
                        checked = autoConnectBeacon,
                        onCheckedChange = { autoConnectBeacon = it }
                    )
                    HorizontalDivider(color = CardBorder)
                    SettingSwitchRow(
                        title = "Multi-Hop A → B → C Relay",
                        subtitle = "Forward unseen alerts within hop TTL limit",
                        checked = autoForward,
                        onCheckedChange = { autoForward = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Max Hop TTL (0..${ProtocolConstants.MAX_TTL})", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = SubtleSurface,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { if (ttl > 0) ttl-- }
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text("-", style = MaterialTheme.typography.titleMedium) }
                            }
                            Text(ttl.toString(), style = MaterialTheme.typography.titleMedium, color = BrandIndigo)
                            Surface(
                                color = SubtleSurface,
                                shape = CircleShape,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { if (ttl < ProtocolConstants.MAX_TTL) ttl++ }
                            ) {
                                Box(contentAlignment = Alignment.Center) { Text("+", style = MaterialTheme.typography.titleMedium) }
                            }
                        }
                    }
                }
            }

            // 3. System Health & Quick Action Rows
            SectionTitle("System Readiness & Cloud")
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoRow("Nearby & BLE Perms", if (transport.hasP2pPermissions && transport.hasBlePermissions) "Granted" else "Action needed")
                    InfoRow("GPS Location", if (transport.hasLocationPermission) "Granted" else "Denied")
                    InfoRow("Battery Optimization", if (transport.isBatteryOptimizationIgnored) "Unrestricted" else "Optimized")
                    InfoRow("AWS Backhaul", if (isOnline) "Online ($syncedCount/$pendingCount pending)" else "Offline ($pendingCount queued)")

                    HorizontalDivider(color = CardBorder)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), shape = RoundedCornerShape(999.dp)) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Diagnostics", color = BrandIndigo)
                        }
                        OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f), shape = RoundedCornerShape(999.dp)) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Battery", color = BrandIndigo)
                        }
                    }
                }
            }

            // 4. Collapsible AWS Cognito & API Config (keeps Settings spacious!)
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingSwitchRow(
                        title = "Auto-Sync When Online",
                        subtitle = "Upload queued reports & S3 photos automatically",
                        checked = autoCloudSync,
                        onCheckedChange = { autoCloudSync = it }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showCognitoEditor = !showCognitoEditor }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (settings.isSignedIn) "Cognito: ${settings.cognitoEmail}" else "AWS Cognito Sign-In (Optional)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Icon(if (showCognitoEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = TextSecondary)
                    }

                    if (showCognitoEditor) {
                        if (settings.isSignedIn) {
                            OutlinedButton(
                                onClick = onSignOutCognito,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(999.dp)
                            ) { Text("Sign Out", color = SosRed) }
                        } else {
                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Email") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onSignInCognito(emailInput, passwordInput) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                    shape = RoundedCornerShape(999.dp)
                                ) { Text("Sign In") }
                                OutlinedButton(
                                    onClick = { onSignUpCognito(emailInput, passwordInput) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(999.dp)
                                ) { Text("Sign Up", color = BrandIndigo) }
                            }
                            OutlinedTextField(
                                value = confirmCodeInput,
                                onValueChange = { confirmCodeInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Verification Code (if signing up)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                            if (confirmCodeInput.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onConfirmCognito(emailInput, confirmCodeInput) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(999.dp)
                                ) { Text("Confirm Code", color = BrandIndigo) }
                            }
                        }
                        if (!authStatusMessage.isNullOrBlank()) {
                            Text(authStatusMessage, style = MaterialTheme.typography.bodyMedium, color = BrandIndigo)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showEndpointEditor = !showEndpointEditor }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("API Gateway Endpoint Settings", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Icon(if (showEndpointEditor) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = TextSecondary)
                    }

                    if (showEndpointEditor) {
                        OutlinedTextField(
                            value = apiUrl,
                            onValueChange = { apiUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("API Gateway Base URL") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("x-api-key") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenCloudSync)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("View Cloud Sync Queue", style = MaterialTheme.typography.bodyMedium, color = BrandIndigo, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = BrandIndigo)
                    }
                }
            }

            // Primary Pill Save Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(999.dp))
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
                        savedBanner = "Preferences saved."
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Preferences", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }

            if (savedBanner != null) {
                Text(savedBanner!!, color = ConnectedGreen, style = MaterialTheme.typography.bodyMedium)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onGenerateSyntheticDrill,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("Add Drill SOS", color = WarningAmber)
                }
                OutlinedButton(
                    onClick = onClearSyntheticDrills,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("Clear Drills", color = TextSecondary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenAppInfo)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Architecture, BLE Limits & About ResQNet", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { ResQNetTopBar(title = "About ResQNet", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                body = "While ResQNet's foreground monitor service runs, filtered BLE scanning works with the screen off. However, if a user force-stops the app in Android Settings or aggressive OEM battery savers kill background services, OS restrictions prevent background scanning until reopened. Whitelist battery optimization in Profile & Settings -> Battery for best resilience."
            )
            InfoCard(
                title = "Multi-Hop Topology Notice",
                body = "Delivery across Device A -> Device B -> Device C requires participating ResQNet devices and a viable radio/store-and-forward path. Bounded by TTL, 24h expiration, and UUID deduplication."
            )
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    SoftCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}
