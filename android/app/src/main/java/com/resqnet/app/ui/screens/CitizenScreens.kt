package com.resqnet.app.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.ui.components.ConnectionStatusBanner
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SeverityBadge
import com.resqnet.app.ui.components.SosReportCard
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

@Composable
fun CitizenHomeScreen(
    displayName: String,
    transport: MeshTransportState,
    isOnline: Boolean,
    reports: List<SosEntity>,
    onCreateSos: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenNetworkStatus: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReportDetails: (String) -> Unit
) {
    val myReports = reports.filter { it.isMine }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "ResQNet • Citizen",
                subtitle = displayName,
                actions = {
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
                ConnectionStatusBanner(
                    transport = transport,
                    isOnline = isOnline,
                    onClick = onOpenNetworkStatus
                )
            }

            item {
                Button(
                    onClick = onCreateSos,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = TextPrimary),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Sos, contentDescription = null, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "SEND EMERGENCY SOS",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Works offline via Wi-Fi Direct & queues for AWS",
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
                    OutlinedButton(
                        onClick = onOpenNearby,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.WifiFind, contentDescription = null, tint = ResponderSky)
                        Spacer(Modifier.width(8.dp))
                        Text("Nearby (${transport.discoveredPeers.size})", color = TextPrimary)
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

            item { SectionTitle("Your Recent SOS Reports") }

            if (myReports.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No SOS Reports Sent Yet",
                        subtitle = "Connect to a nearby Responder via Wi-Fi Direct or create an emergency alert anytime."
                    )
                }
            } else {
                items(myReports.take(10), key = { it.id }) { report ->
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
        includeLocation: Boolean,
        manualLoc: GeoLocation?
    ) -> Unit,
    onBack: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf(EmergencyCategory.TRAPPED) }
    var description by remember { mutableStateOf("") }
    var peopleCount by remember { mutableIntStateOf(1) }
    var injuredCount by remember { mutableIntStateOf(0) }
    var includeLocation by remember { mutableStateOf(true) }
    var capturedLocation by remember { mutableStateOf<GeoLocation?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        capturedLocation = onCaptureLocation()
    }

    val previewPrio = SeverityCalculator.calculate(selectedCategory, peopleCount, injuredCount)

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
                SeverityBadge(previewPrio)
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EmergencyCategory.entries.forEach { cat ->
                    val selected = cat == selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SosRed.copy(alpha = 0.25f),
                            selectedLabelColor = TextPrimary,
                            containerColor = NavySurface,
                            labelColor = TextSecondary
                        )
                    )
                }
            }

            SectionTitle("2. Situation Description")
            OutlinedTextField(
                value = description,
                onValueChange = {
                    description = it.take(1000)
                    validationError = null
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 5,
                label = { Text("Describe hazard, landmarks, medical need") },
                placeholder = { Text("e.g. Trapped on 2nd floor near school gate, water rising") }
            )

            SectionTitle("3. People Affected & Injured")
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
                        }
                    },
                    onIncrement = { if (peopleCount < 999) peopleCount++ },
                    modifier = Modifier.weight(1f)
                )
                StepperCard(
                    label = "Injured",
                    value = injuredCount,
                    onDecrement = { if (injuredCount > 0) injuredCount-- },
                    onIncrement = { if (injuredCount < peopleCount) injuredCount++ },
                    modifier = Modifier.weight(1f)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                    Spacer(Modifier.height(6.dp))
                    val locText = when {
                        !includeLocation -> "Location omitted by user"
                        capturedLocation != null ->
                            "Lat ${"%.5f".format(capturedLocation!!.lat)}, Lng ${"%.5f".format(capturedLocation!!.lng)}"
                        else -> "No cached GPS fix yet (offline GPS fallback will be checked on submit)"
                    }
                    Text(locText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { capturedLocation = onCaptureLocation() },
                        border = BorderStroke(1.dp, NavyBorder)
                    ) {
                        Text("Refresh Device GPS")
                    }
                }
            }

            if (validationError != null) {
                Text(validationError!!, color = SosRed, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = {
                    if (description.trim().isEmpty()) {
                        validationError = "Please enter a brief emergency description before sending."
                    } else {
                        onSubmitSos(
                            selectedCategory,
                            description.trim(),
                            peopleCount,
                            injuredCount,
                            includeLocation,
                            capturedLocation
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = TextPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Sos, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("TRANSMIT SOS NOW", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        topBar = { ResQNetTopBar(title = "SOS Broadcast Status") }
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
                        Text("Emergency Report Saved", style = MaterialTheme.typography.titleLarge)
                    }
                    if (report != null) {
                        Text("Message ID: ${report.id}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Text("Category: ${report.category.name} • Priority P${report.priority}", style = MaterialTheme.typography.bodyLarge)
                        Text(report.description, style = MaterialTheme.typography.bodyLarge)
                        Text("Created: ${formatTimestamp(report.createdAtMs)}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(report.localStatus.displayLabel, colorForLocalStatus(report.localStatus))
                            StatusPill(report.cloudStatus.displayLabel, colorForCloudStatus(report.cloudStatus))
                        }

                        if (report.localStatus == LocalDeliveryStatus.QUEUED) {
                            Text(
                                "No peer TCP socket was connected at submit time. Connect to a nearby Responder on Wi-Fi Direct and it will auto-sync immediately.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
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
                Text("Check Nearby Wi-Fi Direct Devices")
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
                Text("Return to Citizen Home")
            }
        }
    }
}
