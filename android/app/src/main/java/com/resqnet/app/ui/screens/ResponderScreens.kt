package com.resqnet.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.LocalDeliveryStatus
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResponderDashboardScreen(
    settings: UserSettings,
    transport: MeshTransportState,
    isOnline: Boolean,
    reports: List<SosEntity>,
    onOpenNearby: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetails: (String) -> Unit
) {
    var categoryFilter by remember { mutableStateOf<EmergencyCategory?>(null) }

    val activeUnacked = reports.count { it.ackStatus == AckStatus.NONE }
    val ackedCount = reports.count { it.ackStatus == AckStatus.RESPONDER_ACK }
    val resolvedCount = reports.count { it.ackStatus == AckStatus.RESOLVED }
    val pendingCloud = reports.count {
        it.cloudStatus == CloudSyncStatus.PENDING || it.cloudStatus == CloudSyncStatus.FAILED
    }
    val filtered = reports.filter { categoryFilter == null || it.category == categoryFilter }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Responder Console",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DualConnectivityCard(
                    transport = transport,
                    isInternetAvailable = isOnline,
                    pendingCloudCount = pendingCloud,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenCloudSync = onOpenCloudSync
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Unacked", activeUnacked.toString(), SosRed, Modifier.weight(1f))
                    StatTile("Acked", ackedCount.toString(), WarningAmber, Modifier.weight(1f))
                    StatTile("Resolved", resolvedCount.toString(), ConnectedGreen, Modifier.weight(1f))
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onOpenNearby,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.WifiFind, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Nearby (${transport.discoveredPeers.size})")
                    }
                    OutlinedButton(
                        onClick = onOpenHistory,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("History (${reports.size})")
                    }
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = categoryFilter == null,
                        onClick = { categoryFilter = null },
                        label = { Text("ALL (${reports.size})") }
                    )
                    EmergencyCategory.primaryFormCategories().forEach { cat ->
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
            }

            item { SectionTitle("Incoming Emergencies (Priority Sorted)") }

            if (filtered.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No SOS Alerts Received Yet",
                        subtitle = "Discover and connect to Citizen devices via Nearby Devices to receive offline SOS alerts."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { report ->
                    SosReportCard(report = report, onClick = { onOpenDetails(report.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmergencyDetailsScreen(
    report: SosEntity?,
    onAcknowledge: (String, String?) -> Unit,
    onResolve: (String, String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var responderNote by remember { mutableStateOf("") }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Emergency Details",
                subtitle = report?.id?.take(12),
                onBack = onBack
            )
        }
    ) { padding ->
        if (report == null) {
            Column(modifier = Modifier.padding(padding).padding(16.dp)) {
                EmptyPlaceholder("Report Not Found", "This SOS record is unavailable.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeverityBadge(report.priority)
                        StatusPill(report.category.label, ResponderSky)
                    }
                    Text(report.description, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    InfoRow("Sender", report.senderName ?: report.originDeviceId)
                    InfoRow("Affected People", "${report.peopleCount}")
                    InfoRow("Injured People", "${report.injuredCount}")
                    InfoRow("Created", formatTimestamp(report.createdAtMs))
                    InfoRow("Remaining Hop TTL", "${report.ttl}")
                    if (report.hopCount > 0 || report.forwardedToCount > 0) {
                        InfoRow(
                            "Relay Trace",
                            "Hops: ${report.hopCount}" +
                                (report.forwardedFrom?.let { " • From: $it" } ?: "") +
                                " • Relayed: ${report.forwardedToCount}"
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("P2P: ${report.localStatus.displayLabel}", colorForLocalStatus(report.localStatus))
                        StatusPill("AWS: ${report.cloudStatus.displayLabel}", colorForCloudStatus(report.cloudStatus))
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Location Telemetry", style = MaterialTheme.typography.titleMedium)
                    if (report.latitude != null && report.longitude != null) {
                        Text(
                            "Lat: ${"%.6f".format(report.latitude)} | Lng: ${"%.6f".format(report.longitude)}",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (report.locationAccuracy != null) {
                            Text(
                                "Accuracy: ±${report.locationAccuracy.toInt()} m",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("geo:${report.latitude},${report.longitude}?q=${report.latitude},${report.longitude}(ResQNet+SOS)")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            },
                            border = BorderStroke(1.dp, NavyBorder)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Open Coordinates in Maps")
                        }
                    } else {
                        Text("GPS coordinates unavailable for this alert.", color = TextSecondary)
                    }
                }
            }

            if (report.ackStatus != AckStatus.NONE) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavySurface),
                    border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Responder Resolution", style = MaterialTheme.typography.titleMedium, color = ConnectedGreen)
                        InfoRow("Status", report.ackStatus.name)
                        InfoRow("Responder", report.ackBy ?: "Responder")
                        report.ackAtMs?.let { InfoRow("Updated", formatTimestamp(it)) }
                        if (!report.ackNote.isNullOrBlank()) {
                            Text("Note: ${report.ackNote}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (report.localStatus != LocalDeliveryStatus.RESOLVED) {
                SectionTitle("Responder Actions")
                OutlinedTextField(
                    value = responderNote,
                    onValueChange = { responderNote = it.take(300) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Optional Responder Note (sent in ACK)") },
                    placeholder = { Text("e.g. Rescue team en route, ETA 10 min") }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (report.ackStatus == AckStatus.NONE) {
                        Button(
                            onClick = { onAcknowledge(report.id, responderNote) },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = NavyBackground),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Acknowledge")
                        }
                    }

                    Button(
                        onClick = { onResolve(report.id, responderNote) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ConnectedGreen, contentColor = NavyBackground),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Mark Resolved")
                    }
                }
            }
        }
    }
}

@Composable
fun MessageHistoryScreen(
    reports: List<SosEntity>,
    onOpenDetails: (String) -> Unit,
    onBack: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = reports.filter {
        searchQuery.isBlank() ||
            it.description.contains(searchQuery, ignoreCase = true) ||
            it.category.label.contains(searchQuery, ignoreCase = true) ||
            it.category.name.contains(searchQuery, ignoreCase = true) ||
            (it.senderName?.contains(searchQuery, ignoreCase = true) == true)
    }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Message History",
                subtitle = "${reports.size} persisted SOS record(s) in Room",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search category, sender, or message") },
                singleLine = true
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyPlaceholder(
                            title = "No Matching History",
                            subtitle = "All created and received offline SOS messages persist here across app restarts."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { report ->
                        SosReportCard(report = report, onClick = { onOpenDetails(report.id) })
                    }
                }
            }
        }
    }
}
