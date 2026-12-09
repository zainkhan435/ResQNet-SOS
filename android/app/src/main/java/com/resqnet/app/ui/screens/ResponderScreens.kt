package com.resqnet.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SeverityBadge
import com.resqnet.app.ui.components.SosReportCard
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.colorForCloudStatus
import com.resqnet.app.ui.components.colorForLocalStatus
import com.resqnet.app.ui.components.formatTimestamp
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.GreenSoft
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmergencyDetailsScreen(
    report: SosEntity?,
    onAcknowledge: (String, String?) -> Unit,
    onResolve: (String, String?) -> Unit,
    onOpenNearby: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var responderNote by remember { mutableStateOf("") }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Emergency Tracking",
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

        val relayPath = report.relayPathList().ifEmpty { listOf(report.senderName ?: report.originDeviceId) }
        val reachedDevices = report.reachedDevicesList()
        val isQueuedOrBeyond = report.localStatus.rank >= LocalDeliveryStatus.QUEUED.rank
        val isSent = report.localStatus.rank >= LocalDeliveryStatus.SENDING.rank
        val isDelivered = report.localStatus.rank >= LocalDeliveryStatus.DELIVERED_TO_PEER.rank
        val isRelayed = report.forwardedThroughRelay || report.forwardedToCount > 0 || relayPath.size > 1
        val isAcked = report.ackStatus != AckStatus.NONE
        val isSyncedAws = report.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Summary Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeverityBadge(report.priority)
                        StatusPill(report.category.label, BrandIndigo)
                    }
                    Text(report.description, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    InfoRow("Origin Device", report.senderName ?: report.originDeviceId)
                    InfoRow("Affected / Injured", "${report.peopleCount} affected • ${report.injuredCount} injured")
                    InfoRow("Created", formatTimestamp(report.createdAtMs))
                    InfoRow("Expires", formatTimestamp(report.expiresAtMs))

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(report.localStatus.displayLabel, colorForLocalStatus(report.localStatus))
                        StatusPill(report.cloudStatus.displayLabel, colorForCloudStatus(report.cloudStatus))
                    }
                }
            }

            // 2. Device A -> B -> C Visual Relay Path
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multi-Hop Relay Path (TTL ${report.ttl})", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            text = "${reachedDevices.size} Reached",
                            color = if (reachedDevices.isNotEmpty()) ConnectedGreen else WarningAmber
                        )
                    }

                    RelayVisualChain(relayPath = relayPath)

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        relayPath.forEachIndexed { idx, node ->
                            Surface(
                                color = BrandSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    text = node,
                                    color = BrandIndigo,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            if (idx < relayPath.lastIndex) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "to",
                                    tint = BrandBlue,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .align(Alignment.CenterVertically)
                                )
                            }
                        }
                    }

                    if (reachedDevices.isNotEmpty()) {
                        Text(
                            text = "Confirmed Devices: ${reachedDevices.joinToString(", ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        OutlinedButton(
                            onClick = onOpenNearby,
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open Nearby Devices to Transfer / Relay", color = BrandIndigo)
                        }
                    }
                }
            }

            // 3. Complete 8-Milestone Tracking Pipeline
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Delivery & Broadcast Milestones")
                    TrackingStepRow("1. Saved locally (Room Database)", true, ConnectedGreen)
                    TrackingStepRow("2. Emergency beacon broadcast (BLE)", report.beaconBroadcasted, BrandBlue)
                    TrackingStepRow("3. Emergency detected via BLE alert", report.detectedViaBle, BrandIndigo)
                    TrackingStepRow("4. Queued for P2P transfer", isQueuedOrBeyond, if (isSent) ConnectedGreen else WarningAmber)
                    TrackingStepRow("5. Sent to peer (Wi-Fi Direct TCP)", isSent, BrandBlue)
                    TrackingStepRow("6. Delivered to peer (HAVE receipt)", isDelivered, ConnectedGreen)
                    TrackingStepRow("7. Forwarded through relay (A → B → C)", isRelayed, BrandIndigo)
                    TrackingStepRow("8. Synchronized with AWS Cloud", isSyncedAws, if (isSyncedAws) ConnectedGreen else WarningAmber)
                }
            }

            // 4. Location & Optional S3 Attachment
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Location & Scene Media", style = MaterialTheme.typography.titleMedium)
                    if (report.latitude != null && report.longitude != null) {
                        Text(
                            text = "Coordinates: ${"%.6f".format(report.latitude)}, ${"%.6f".format(report.longitude)}" +
                                (report.locationAccuracy?.let { " (±${it.toInt()} m radius)" } ?: ""),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("geo:${report.latitude},${report.longitude}?q=${report.latitude},${report.longitude}(ResQNet+SOS)")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            },
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(8.dp))
                            Text("Open in Maps", color = BrandIndigo)
                        }
                    } else {
                        Text("GPS coordinates unavailable for this alert.", color = TextSecondary)
                    }

                    if (!report.s3AttachmentKey.isNullOrBlank()) {
                        Text("Uploaded to AWS S3: ${report.s3AttachmentKey}", color = ConnectedGreen, style = MaterialTheme.typography.bodyMedium)
                    } else if (!report.localAttachmentUri.isNullOrBlank()) {
                        Text("Scene photo saved locally (will upload to AWS S3 when online).", color = WarningAmber, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (report.ackStatus != AckStatus.NONE) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = GreenSoft),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Responder Status Confirmed", style = MaterialTheme.typography.titleMedium, color = ConnectedGreen)
                        InfoRow("Status", report.ackStatus.name)
                        InfoRow("Responder", report.ackBy ?: "Responder")
                        report.ackAtMs?.let { InfoRow("Updated", formatTimestamp(it)) }
                        if (!report.ackNote.isNullOrBlank()) {
                            Text("Note: ${report.ackNote}", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }

            if (report.localStatus != LocalDeliveryStatus.RESOLVED) {
                SectionTitle("Responder Acknowledgement")
                OutlinedTextField(
                    value = responderNote,
                    onValueChange = { responderNote = it.take(300) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Responder Note (relayed back to sender & AWS)") },
                    placeholder = { Text("e.g. Ambulance unit dispatched, ETA 8 min") }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (report.ackStatus == AckStatus.NONE) {
                        Button(
                            onClick = { onAcknowledge(report.id, responderNote) },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp)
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
                        colors = ButtonDefaults.buttonColors(containerColor = ConnectedGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp)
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
private fun RelayVisualChain(relayPath: List<String>) {
    val displaySlots = listOf(
        relayPath.getOrNull(0) ?: "Device A",
        relayPath.getOrNull(1) ?: "Relay B",
        relayPath.getOrNull(2) ?: "Node C"
    )
    val reachedCount = relayPath.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SubtleSurface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 28.dp)
            ) {
                val midY = size.height / 2f
                drawLine(
                    color = CardBorder,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
                val activeFrac = when {
                    reachedCount >= 3 -> 1f
                    reachedCount == 2 -> 0.5f
                    else -> 0.05f
                }
                drawLine(
                    brush = PrimaryGradient,
                    start = Offset(0f, midY),
                    end = Offset(size.width * activeFrac, midY),
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                displaySlots.forEachIndexed { idx, label ->
                    val reached = idx < reachedCount
                    val shortTag = ('A' + idx).toString()
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(84.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (reached) BrandIndigo else CardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortTag,
                                color = if (reached) Color.White else TextSecondary,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (reached) label else "Pending $shortTag",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (reached) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackingStepRow(label: String, done: Boolean, activeColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (done) activeColor.copy(alpha = 0.14f) else SubtleSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (done) activeColor else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
            color = if (done) TextPrimary else TextSecondary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageHistoryScreen(
    reports: List<SosEntity>,
    onQuickSos: () -> Unit,
    onOpenDetails: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("ALL") }

    val filtered = reports.filter { report ->
        val matchesText = searchQuery.isBlank() ||
            report.description.contains(searchQuery, ignoreCase = true) ||
            report.category.label.contains(searchQuery, ignoreCase = true) ||
            (report.senderName?.contains(searchQuery, ignoreCase = true) == true)

        val matchesFilter = when (filterMode) {
            "CRITICAL" -> report.priority >= 4
            "RELAYED" -> report.forwardedThroughRelay || report.forwardedToCount > 0 || report.hopCount > 1
            "PENDING_AWS" -> report.cloudStatus != CloudSyncStatus.SYNCED_TO_AWS
            "RESOLVED" -> report.ackStatus == AckStatus.RESOLVED
            else -> true
        }
        matchesText && matchesFilter
    }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "History",
                subtitle = "${reports.size} emergency report(s)",
                onBack = onBack,
                onQuickSos = onQuickSos
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search category, sender, or message") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ALL" to "All",
                    "CRITICAL" to "Critical",
                    "RELAYED" to "Relayed",
                    "PENDING_AWS" to "Pending AWS",
                    "RESOLVED" to "Resolved"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrandIndigo,
                            selectedLabelColor = Color.White,
                            containerColor = CardSurface,
                            labelColor = TextPrimary
                        )
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        EmptyPlaceholder(
                            title = "No Matching Reports",
                            subtitle = "Created, received, and relayed SOS reports stay safely saved in Room across restarts."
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
