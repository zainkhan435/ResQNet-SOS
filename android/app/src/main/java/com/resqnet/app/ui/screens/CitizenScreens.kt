package com.resqnet.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.components.BleEmergencyDetectedBanner
import com.resqnet.app.ui.components.DualConnectivityCard
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.GradientBannerCard
import com.resqnet.app.ui.components.MeshSummaryChartCard
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SeverityBadge
import com.resqnet.app.ui.components.SosReportCard
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.DeepPurpleBlueGradient
import com.resqnet.app.ui.theme.SosGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun CitizenHomeScreen(
    settings: UserSettings,
    transport: MeshTransportState,
    isOnline: Boolean,
    reports: List<SosEntity>,
    onCreateSos: () -> Unit,
    onReceiveDetectedBeacon: () -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onOpenNearby: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenReportDetails: (String) -> Unit
) {
    val pendingCloudCount = reports.count {
        it.cloudStatus == CloudSyncStatus.PENDING || it.cloudStatus == CloudSyncStatus.FAILED
    }
    val relayedCount = reports.count { it.forwardedThroughRelay || it.forwardedToCount > 0 }
    val participatingNearbyCount = (transport.discoveredPeers.size + transport.blePeers.size).coerceAtLeast(
        transport.bleDetectedBeacons.size
    )

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "ResQNet",
                subtitle = "${settings.displayName} • ${settings.deviceId}",
                actions = {
                    IconButton(onClick = {
                        val next = if (settings.role == UserRole.CITIZEN) UserRole.RESPONDER else UserRole.CITIZEN
                        onSwitchRole(next)
                    }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Mode", tint = BrandIndigo)
                    }
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = BrandIndigo)
                    }
                    IconButton(onClick = onOpenCloudSync) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Cloud Sync", tint = BrandIndigo)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (transport.bleDetectedBeacons.isNotEmpty()) {
                item {
                    BleEmergencyDetectedBanner(
                        detections = transport.bleDetectedBeacons,
                        autoTransferMessage = transport.autoTransferMessage,
                        onReceiveNow = onReceiveDetectedBeacon,
                        onDismissOrView = onOpenNearby
                    )
                }
            }

            // Hero Purple-to-Blue Gradient Protection Card
            item {
                GradientBannerCard(brush = DeepPurpleBlueGradient) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.MedicalServices, contentDescription = null, tint = Color.White)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (settings.role == UserRole.RESPONDER) "Responder Mode" else "Protection Active",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (settings.autoForwardEnabled) {
                                            "Multi-hop A→B→C Relay • TTL ${settings.defaultTtl}"
                                        } else {
                                            "Direct Peer Mode • Relay OFF"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }

                            Surface(
                                color = Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable {
                                    val next = if (settings.role == UserRole.CITIZEN) UserRole.RESPONDER else UserRole.CITIZEN
                                    onSwitchRole(next)
                                }
                            ) {
                                Text(
                                    text = if (settings.role == UserRole.RESPONDER) "RESPONDER" else "CITIZEN",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            transport.activeBroadcastBeaconCount > 0 && transport.isBleAdvertising -> "BLE SOS TX ON"
                                            transport.isBleScanning -> "BLE Auto-Alert ON"
                                            !transport.isBluetoothEnabled -> "BT Off"
                                            else -> "BLE Standby"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onOpenNearby)
                            ) {
                                Text(
                                    text = "$participatingNearbyCount nearby • ${transport.tcpConnectedPeers.size} linked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Prominent SOS CTA Button (Red Reserved Exclusively for SOS)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onCreateSos),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SosGradient)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Sos, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SEND EMERGENCY SOS",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Broadcasts BLE alert • Relays A→B→C • Syncs to AWS",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            item {
                DualConnectivityCard(
                    transport = transport,
                    isInternetAvailable = isOnline,
                    pendingCloudCount = pendingCloudCount,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenCloudSync = onOpenCloudSync
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Nearby",
                        value = participatingNearbyCount.toString(),
                        accent = BrandIndigo,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenNearby)
                    )
                    StatTile(
                        label = "Linked TCP",
                        value = transport.tcpConnectedPeers.size.toString(),
                        accent = if (transport.isTcpReady) ConnectedGreen else WarningAmber,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenNearby)
                    )
                    StatTile(
                        label = "Relayed",
                        value = relayedCount.toString(),
                        accent = BrandBlue,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenHistory)
                    )
                }
            }

            item {
                MeshSummaryChartCard(reports = reports, onClick = onOpenHistory)
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle(
                        if (settings.role == UserRole.RESPONDER) "Active Responder Queue" else "Recent Emergency Reports"
                    )
                    Text(
                        text = "View All (${reports.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandIndigo,
                        modifier = Modifier.clickable(onClick = onOpenHistory)
                    )
                }
            }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "Monitoring Nearby Emergencies",
                        subtitle = "BLE automatic alerts stay active in the background. Tap SEND EMERGENCY SOS to broadcast an SOS anytime."
                    )
                }
            } else {
                val displayReports = if (settings.role == UserRole.RESPONDER) {
                    reports.sortedWith(compareByDescending<SosEntity> { it.ackStatus == AckStatus.NONE }.thenByDescending { it.priority })
                } else {
                    reports
                }
                items(displayReports.take(6), key = { it.id }) { report ->
                    SosReportCard(report = report, onClick = { onOpenReportDetails(report.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateSosScreen(
    confirmedLocation: GeoLocation?,
    hasConfirmedLocationOverride: Boolean,
    onCaptureLocation: () -> GeoLocation?,
    onOpenLocationConfirmation: (GeoLocation?) -> Unit,
    onSubmitSos: (
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        priority: Int,
        includeLocation: Boolean,
        manualLoc: GeoLocation?,
        attachmentUri: String?
    ) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(EmergencyCategory.MEDICAL) }
    var peopleCount by remember { mutableIntStateOf(1) }
    var injuredCount by remember { mutableIntStateOf(0) }
    var selectedPriority by remember { mutableIntStateOf(SeverityCalculator.calculate(EmergencyCategory.MEDICAL, 1, 0)) }
    var customPriorityChosen by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var includeLocation by remember { mutableStateOf(true) }
    var activeLocation by remember(confirmedLocation, hasConfirmedLocationOverride) {
        mutableStateOf(confirmedLocation)
    }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            attachmentUri = uri.toString()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasConfirmedLocationOverride && hasLocationPermission() && activeLocation == null) {
            activeLocation = onCaptureLocation()
        }
    }

    fun recomputeSuggestedPriority(cat: EmergencyCategory, people: Int, injured: Int) {
        if (!customPriorityChosen) {
            selectedPriority = SeverityCalculator.calculate(cat, people, injured)
        }
    }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Emergency SOS",
                subtitle = "Saves locally • Broadcasts BLE beacon • Relays via P2P",
                onBack = onBack
            )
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("1. Emergency Category")
                SeverityBadge(selectedPriority)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmergencyCategory.primaryFormCategories().forEach { cat ->
                    val selected = cat == selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedCategory = cat
                            recomputeSuggestedPriority(cat, peopleCount, injuredCount)
                        },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SosRed,
                            selectedLabelColor = Color.White,
                            containerColor = CardSurface,
                            labelColor = TextPrimary
                        )
                    )
                }
            }

            SectionTitle("2. Priority Level")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 4, 3, 2, 1).forEach { prio ->
                    FilterChip(
                        selected = selectedPriority == prio,
                        onClick = {
                            customPriorityChosen = true
                            selectedPriority = prio
                        },
                        label = { Text("P$prio ${SeverityCalculator.labelForPriority(prio)}") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (prio >= 4) SosRed else BrandIndigo,
                            selectedLabelColor = Color.White,
                            containerColor = CardSurface,
                            labelColor = TextPrimary
                        )
                    )
                }
            }

            SectionTitle("3. Description (Optional)")
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 5,
                label = { Text("Hazard details, floor, landmarks, medical need") },
                placeholder = { Text("Optional — tap confirm below to broadcast immediately") }
            )

            SectionTitle("4. Affected & Injured People")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StepperCard(
                    label = "Affected",
                    value = peopleCount,
                    onDecrement = {
                        if (peopleCount > 1) {
                            peopleCount--
                            if (injuredCount > peopleCount) injuredCount = peopleCount
                            recomputeSuggestedPriority(selectedCategory, peopleCount, injuredCount)
                        }
                    },
                    onIncrement = {
                        if (peopleCount < 999) {
                            peopleCount++
                            recomputeSuggestedPriority(selectedCategory, peopleCount, injuredCount)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                StepperCard(
                    label = "Injured",
                    value = injuredCount,
                    onDecrement = {
                        if (injuredCount > 0) {
                            injuredCount--
                            recomputeSuggestedPriority(selectedCategory, peopleCount, injuredCount)
                        }
                    },
                    onIncrement = {
                        if (injuredCount < peopleCount) {
                            injuredCount++
                            recomputeSuggestedPriority(selectedCategory, peopleCount, injuredCount)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Location Confirmation Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(8.dp))
                            Text("Location Coordinates", style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(checked = includeLocation, onCheckedChange = { includeLocation = it })
                    }

                    val locText = when {
                        !includeLocation -> "Location omitted by user"
                        activeLocation != null ->
                            "Confirmed: ${"%.5f".format(activeLocation!!.lat)}, ${"%.5f".format(activeLocation!!.lng)}" +
                                (activeLocation!!.acc?.let { " (±${it.toInt()}m)" } ?: "")
                        !hasLocationPermission() -> "Permission needed or tap Edit Location"
                        else -> "No cached GPS fix yet — tap Verify / Edit Location"
                    }
                    Text(locText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    if (includeLocation) {
                        OutlinedButton(
                            onClick = { onOpenLocationConfirmation(activeLocation) },
                            border = BorderStroke(1.dp, BrandIndigo.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.EditLocationAlt, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(6.dp))
                            Text("Verify / Edit Location", color = BrandIndigo)
                        }
                    }
                }
            }

            // Optional Scene Photo Attachment (AWS S3)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Optional Photo (AWS S3)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (attachmentUri != null) "Attached — uploads to S3 when online" else "Attach scene photo (optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (attachmentUri != null) ConnectedGreen else TextSecondary
                        )
                    }
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, tint = BrandIndigo)
                        Spacer(Modifier.width(4.dp))
                        Text(if (attachmentUri != null) "Change" else "Attach", color = BrandIndigo)
                    }
                }
            }

            // Red Gradient SOS Trigger
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SosGradient)
                    .clickable(enabled = !submitting) {
                        submitting = true
                        val canAttachLoc = includeLocation && (activeLocation != null || hasLocationPermission())
                        onSubmitSos(
                            selectedCategory,
                            description.trim(),
                            peopleCount,
                            injuredCount,
                            selectedPriority,
                            canAttachLoc,
                            activeLocation,
                            attachmentUri
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sos, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (submitting) "DISPATCHING SOS..." else "CONFIRM & BROADCAST SOS",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperCard(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease")
                }
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                IconButton(onClick = onIncrement) {
                    Icon(Icons.Default.Add, contentDescription = "Increase")
                }
            }
        }
    }
}
