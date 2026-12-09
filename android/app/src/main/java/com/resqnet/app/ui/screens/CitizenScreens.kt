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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.resqnet.app.ui.components.DualConnectivityCard
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SeverityBadge
import com.resqnet.app.ui.components.SosReportCard
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TealPrimary
import com.resqnet.app.ui.theme.TealSoft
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

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "ResQNet Emergency",
                subtitle = "${settings.displayName} • ${settings.role.displayName} (${settings.deviceId})",
                actions = {
                    IconButton(onClick = {
                        val next = if (settings.role == UserRole.CITIZEN) UserRole.RESPONDER else UserRole.CITIZEN
                        onSwitchRole(next)
                    }) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Role", tint = TealPrimary)
                    }
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = TealPrimary)
                    }
                    IconButton(onClick = onOpenCloudSync) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Cloud Sync", tint = TealPrimary)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (settings.role == UserRole.RESPONDER) Icons.Default.LocalHospital else Icons.Default.MedicalServices,
                                    contentDescription = null,
                                    tint = TealPrimary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (settings.role == UserRole.RESPONDER) "Responder Mode Active" else "Citizen Protection Active",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (settings.autoForwardEnabled) {
                                        "Multi-hop A→B→C relay ON • TTL ${settings.defaultTtl}"
                                    } else {
                                        "Direct P2P only • Relay OFF"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Surface(
                            color = TealSoft,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.clickable {
                                val next = if (settings.role == UserRole.CITIZEN) UserRole.RESPONDER else UserRole.CITIZEN
                                onSwitchRole(next)
                            }
                        ) {
                            Text(
                                text = if (settings.role == UserRole.RESPONDER) "RESPONDER" else "CITIZEN",
                                color = TealPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
                Button(
                    onClick = onCreateSos,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(88.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Default.Sos, contentDescription = null, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "SEND EMERGENCY SOS",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Saves offline • Relays A→B→C • Syncs to AWS later",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Nearby Peers",
                        value = (transport.discoveredPeers.size + transport.blePeers.size).toString(),
                        accent = TealPrimary,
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
                        accent = TealPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onOpenHistory)
                    )
                }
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
                        color = TealPrimary,
                        modifier = Modifier.clickable(onClick = onOpenHistory)
                    )
                }
            }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No Emergency Reports Yet",
                        subtitle = "Tap Nearby in the bottom bar to link phones offline, or tap SEND EMERGENCY SOS anytime."
                    )
                }
            } else {
                val displayReports = if (settings.role == UserRole.RESPONDER) {
                    reports.sortedWith(compareByDescending<SosEntity> { it.ackStatus == AckStatus.NONE }.thenByDescending { it.priority })
                } else {
                    reports
                }
                items(displayReports.take(8), key = { it.id }) { report ->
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
            ResQNetTopBar(title = "Emergency Entry", subtitle = "Creates offline SOS & queues for relay/AWS", onBack = onBack)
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
                            selectedContainerColor = if (prio >= 4) SosRed else TealPrimary,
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
                label = { Text("Describe hazard, floor, landmarks, medical need") },
                placeholder = { Text("Optional — leave empty to transmit immediate SOS") }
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
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Location Information", style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(checked = includeLocation, onCheckedChange = { includeLocation = it })
                    }

                    val locText = when {
                        !includeLocation -> "Location omitted by user"
                        activeLocation != null ->
                            "Confirmed: ${"%.5f".format(activeLocation!!.lat)}, ${"%.5f".format(activeLocation!!.lng)}"
                        !hasLocationPermission() -> "Permission needed or edit manually"
                        else -> "No cached GPS fix yet — tap Confirm / Edit Location"
                    }
                    Text(locText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    if (includeLocation) {
                        OutlinedButton(
                            onClick = { onOpenLocationConfirmation(activeLocation) },
                            border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Default.EditLocationAlt, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(6.dp))
                            Text("Confirm / Edit Location", color = TealPrimary)
                        }
                    }
                }
            }

            // Optional Photo Attachment for S3
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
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
                            text = if (attachmentUri != null) "Photo attached — uploads when online" else "Attach scene photo (synced to S3 when online)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (attachmentUri != null) ConnectedGreen else TextSecondary
                        )
                    }
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, tint = TealPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text(if (attachmentUri != null) "Change" else "Attach")
                    }
                }
            }

            Button(
                onClick = {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Sos, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("CONFIRM & SEND SOS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(14.dp)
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
