package com.resqnet.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.WifiFind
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.ui.components.DualConnectivityCard
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SeverityBadge
import com.resqnet.app.ui.components.SosReportCard
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.colorForCloudStatus
import com.resqnet.app.ui.components.colorForLocalStatus
import com.resqnet.app.ui.components.formatTimestamp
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
fun CitizenHomeScreen(
    settings: UserSettings,
    transport: MeshTransportState,
    isOnline: Boolean,
    reports: List<SosEntity>,
    onCreateSos: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReportDetails: (String) -> Unit
) {
    val myReports = reports.filter { it.isMine }
    val pendingCloudCount = reports.count { it.cloudStatus == CloudSyncStatus.PENDING || it.cloudStatus == CloudSyncStatus.FAILED }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "ResQNet • Citizen",
                subtitle = "${settings.displayName} (${settings.deviceId})",
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = ResponderSky)
                    }
                    IconButton(onClick = onOpenCloudSync) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Cloud Sync", tint = ResponderSky)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextPrimary)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                        .height(86.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = TextPrimary),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Sos, contentDescription = null, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "SEND EMERGENCY SOS",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Saves offline immediately • Delivers via Wi-Fi Direct",
                            style = MaterialTheme.typography.bodyMedium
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
                        label = "Discovered Peers",
                        value = transport.discoveredPeers.size.toString(),
                        accent = ResponderSky,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "TCP Linked",
                        value = transport.tcpConnectedPeers.size.toString(),
                        accent = if (transport.isTcpReady) ConnectedGreen else WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Local SOS",
                        value = reports.size.toString(),
                        accent = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenNearby,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.WifiFind, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nearby Devices")
                    }
                    OutlinedButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, tint = ResponderSky)
                        Spacer(Modifier.width(8.dp))
                        Text("History (${reports.size})", color = TextPrimary)
                    }
                }
            }

            item { SectionTitle("Recent SOS Reports") }

            if (reports.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No SOS Messages Stored",
                        subtitle = "Tap Nearby Devices to connect via Wi-Fi Direct, or tap SEND EMERGENCY SOS anytime—even completely offline."
                    )
                }
            } else {
                val displayList = if (myReports.isNotEmpty()) myReports else reports
                items(displayList.take(10), key = { it.id }) { report ->
                    SosReportCard(report = report, onClick = { onOpenReportDetails(report.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateSosScreen(
    onCaptureLocation: () -> GeoLocation?,
    onSubmitSos: (
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        priority: Int,
        includeLocation: Boolean,
        manualLoc: GeoLocation?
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
    var capturedLocation by remember { mutableStateOf<GeoLocation?>(null) }

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var locationGranted by remember { mutableStateOf(hasLocationPermission()) }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        locationGranted = hasLocationPermission()
        if (locationGranted) {
            capturedLocation = onCaptureLocation()
        }
    }

    LaunchedEffect(locationGranted) {
        if (locationGranted) {
            capturedLocation = onCaptureLocation()
        }
    }

    fun recomputeSuggestedPriority(cat: EmergencyCategory, people: Int, injured: Int) {
        if (!customPriorityChosen) {
            selectedPriority = SeverityCalculator.calculate(cat, people, injured)
        }
    }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(title = "Create Emergency SOS", onBack = onBack)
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
                            selectedContainerColor = SosRed.copy(alpha = 0.28f),
                            selectedLabelColor = TextPrimary,
                            containerColor = NavySurface,
                            labelColor = TextSecondary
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
                            selectedContainerColor = if (prio >= 4) SosRed.copy(alpha = 0.25f) else ResponderSky.copy(alpha = 0.22f),
                            selectedLabelColor = TextPrimary,
                            containerColor = NavySurface,
                            labelColor = TextSecondary
                        )
                    )
                }
            }

            SectionTitle("3. Emergency Message (Optional)")
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 5,
                label = { Text("Optional details, floor, landmarks, medical need") },
                placeholder = { Text("Leave blank to send quick SOS, or describe your situation") }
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

            Card(
                modifier = Modifier.fillMaxWidth(),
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = ConnectedGreen)
                            Spacer(Modifier.width(8.dp))
                            Text("Attach GPS Coordinates", style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(checked = includeLocation, onCheckedChange = { includeLocation = it })
                    }

                    val locText = when {
                        !includeLocation -> "Location omitted by user"
                        !locationGranted -> "Location permission not granted (SOS will still send without GPS)"
                        capturedLocation != null ->
                            "GPS Ready: ${"%.5f".format(capturedLocation!!.lat)}, ${"%.5f".format(capturedLocation!!.lng)}"
                        else -> "Location permission granted — no cached GPS fix available yet"
                    }
                    Text(locText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    if (includeLocation && !locationGranted) {
                        OutlinedButton(
                            onClick = {
                                locPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            border = BorderStroke(1.dp, NavyBorder)
                        ) {
                            Text("Grant GPS Location Permission")
                        }
                    } else if (includeLocation) {
                        OutlinedButton(
                            onClick = { capturedLocation = onCaptureLocation() },
                            border = BorderStroke(1.dp, NavyBorder)
                        ) {
                            Text("Refresh Device GPS")
                        }
                    }
                }
            }

            Button(
                onClick = {
                    onSubmitSos(
                        selectedCategory,
                        description.trim(),
                        peopleCount,
                        injuredCount,
                        selectedPriority,
                        includeLocation && locationGranted,
                        capturedLocation
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = TextPrimary),
                shape = RoundedCornerShape(14.dp)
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
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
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

@Composable
fun SosConfirmationScreen(
    report: SosEntity?,
    onOpenNearby: () -> Unit,
    onOpenHistory: () -> Unit,
    onDoneHome: () -> Unit
) {
    Scaffold(
        containerColor = NavyBackground,
        topBar = { ResQNetTopBar(title = "SOS Saved & Dispatched") }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ConnectedGreen, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Stored Safely in Room DB", style = MaterialTheme.typography.titleLarge)
                    }
                    if (report != null) {
                        Text("Message ID: ${report.id}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Text("Category: ${report.category.label} • Priority P${report.priority}", style = MaterialTheme.typography.bodyLarge)
                        Text(report.description, style = MaterialTheme.typography.bodyLarge)
                        Text("Created: ${formatTimestamp(report.createdAtMs)}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("P2P: ${report.localStatus.displayLabel}", colorForLocalStatus(report.localStatus))
                            StatusPill("AWS: ${report.cloudStatus.displayLabel}", colorForCloudStatus(report.cloudStatus))
                        }

                        if (report.localStatus == LocalDeliveryStatus.QUEUED || report.localStatus == LocalDeliveryStatus.CREATED) {
                            Text(
                                "Queued locally because no Wi-Fi Direct peer is connected yet. Connect via Nearby Devices and ResQNet will automatically transmit it.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarningAmber
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onOpenNearby,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Open Nearby Devices (Wi-Fi Direct)")
            }

            OutlinedButton(
                onClick = onOpenHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("View Message History")
            }

            OutlinedButton(
                onClick = onDoneHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Return Home")
            }
        }
    }
}
