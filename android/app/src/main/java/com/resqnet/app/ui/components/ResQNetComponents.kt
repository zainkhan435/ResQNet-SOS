package com.resqnet.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.network.DiscoveryStatus
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.BleEmergencyDetection
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SosRedSoft
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResQNetTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onQuickSos: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = AppBackground,
            titleContentColor = TextPrimary
        ),
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
            }
        },
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            if (onQuickSos != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SosRed,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clickable(onClick = onQuickSos)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sos,
                            contentDescription = "Emergency SOS",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "SOS",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            actions()
        }
    )
}

@Composable
fun GradientBannerCard(
    modifier: Modifier = Modifier,
    brush: Brush = PrimaryGradient,
    cornerRadiusDp: Int = 22,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadiusDp.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush)
                .padding(18.dp)
        ) {
            content()
        }
    }
}

@Composable
fun BleEmergencyDetectedBanner(
    detections: List<BleEmergencyDetection>,
    autoTransferMessage: String?,
    onReceiveNow: () -> Unit,
    onDismissOrView: () -> Unit
) {
    if (detections.isEmpty()) return
    val top = detections.first()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SosRedSoft),
        border = BorderStroke(1.dp, SosRed.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SosRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEARBY EMERGENCY DETECTED (${detections.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = SosRed,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${top.category.label} • P${top.priority} (${SeverityCalculator.labelForPriority(top.priority)})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                StatusPill(text = "${top.rssi} dBm", color = SosRed)
            }

            Text(
                text = "BLE Beacon ${top.senderTag} detected at ${formatTimestamp(top.detectedAtMs)}. " +
                    (autoTransferMessage ?: "Tap below to connect Wi-Fi Direct and retrieve complete SOS details."),
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onReceiveNow,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Receive Complete SOS", fontWeight = FontWeight.Bold)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    modifier = Modifier
                        .clickable(onClick = onDismissOrView)
                        .align(Alignment.CenterVertically)
                ) {
                    Text(
                        text = "Nearby",
                        color = BrandIndigo,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MeshSummaryChartCard(
    reports: List<SosEntity>,
    onClick: () -> Unit
) {
    val total = reports.size
    val deliveredOrAcked = reports.count {
        it.localStatus.rank >= LocalDeliveryStatus.DELIVERED_TO_PEER.rank
    }
    val relayed = reports.count { it.forwardedThroughRelay || it.forwardedToCount > 0 || it.hopCount > 1 }
    val synced = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val deliveryRatio = if (total == 0) 0f else deliveredOrAcked.toFloat() / total.toFloat()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
                Canvas(modifier = Modifier.size(64.dp)) {
                    val strokeWidth = 8.dp.toPx()
                    drawArc(
                        color = SubtleSurface,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth)
                    )
                    if (total > 0) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(BrandIndigo, BrandBlue, ConnectedGreen, BrandIndigo)),
                            startAngle = -90f,
                            sweepAngle = (360f * deliveryRatio).coerceAtLeast(14f),
                            useCenter = false,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }
                Text(
                    text = if (total == 0) "0%" else "${(deliveryRatio * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = BrandIndigo,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Emergency Delivery Overview",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                ) {
                    val bgW = size.width
                    drawRoundRect(
                        color = SubtleSurface,
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    if (total > 0) {
                        val delivW = (bgW * (deliveredOrAcked.toFloat() / total)).coerceIn(8f, bgW)
                        drawRoundRect(
                            brush = PrimaryGradient,
                            topLeft = Offset.Zero,
                            size = Size(delivW, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
                Text(
                    text = "$total total • $deliveredOrAcked peer delivered • $relayed relayed • $synced AWS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.11f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SeverityBadge(priority: Int) {
    val color = when {
        priority >= 4 -> SosRed
        priority == 3 -> WarningAmber
        else -> BrandIndigo
    }
    StatusPill(text = "P$priority ${SeverityCalculator.labelForPriority(priority)}", color = color)
}

fun colorForLocalStatus(status: LocalDeliveryStatus): Color = when (status) {
    LocalDeliveryStatus.CREATED -> BrandIndigo
    LocalDeliveryStatus.QUEUED -> WarningAmber
    LocalDeliveryStatus.SENDING -> BrandBlue
    LocalDeliveryStatus.DELIVERED_TO_PEER -> ConnectedGreen
    LocalDeliveryStatus.ACKNOWLEDGED -> ConnectedGreen
    LocalDeliveryStatus.RESOLVED -> ConnectedGreen
}

fun colorForCloudStatus(status: CloudSyncStatus): Color = when (status) {
    CloudSyncStatus.PENDING -> WarningAmber
    CloudSyncStatus.SYNCING -> BrandBlue
    CloudSyncStatus.SYNCED_TO_AWS -> ConnectedGreen
    CloudSyncStatus.FAILED -> SosRed
}

@Composable
fun DualConnectivityCard(
    transport: MeshTransportState,
    isInternetAvailable: Boolean,
    pendingCloudCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCloudSync: () -> Unit
) {
    val (p2pColor, p2pTitle, p2pSubtitle) = when {
        transport.bleDetectedBeacons.isNotEmpty() && !transport.isTcpReady -> Triple(
            SosRed,
            "${transport.bleDetectedBeacons.size} BLE Alert Nearby",
            "Auto-discovering Wi-Fi Direct to receive"
        )
        transport.isTcpReady -> Triple(
            ConnectedGreen,
            "Wi-Fi Direct Linked (${transport.tcpConnectedPeers.size})",
            "TCP 8888 active • ${transport.role.name}"
        )
        transport.isGroupFormed -> Triple(
            WarningAmber,
            "P2P Group (${transport.role.name})",
            "Opening TCP port 8888..."
        )
        !transport.isWifiAdapterEnabled -> Triple(
            SosRed,
            "Wi-Fi Disabled",
            "Enable Wi-Fi for P2P transfer"
        )
        transport.discoveryStatus == DiscoveryStatus.SCANNING ||
            transport.discoveryStatus == DiscoveryStatus.ACTIVE -> Triple(
            BrandIndigo,
            "Scanning Peers",
            "${transport.discoveredPeers.size} Wi-Fi Direct • ${transport.blePeers.size} BLE"
        )
        transport.isBleScanning -> Triple(
            BrandBlue,
            "BLE Monitor Active",
            "${transport.blePeers.size} nearby • ${transport.discoveredPeers.size} P2P"
        )
        else -> Triple(
            WarningAmber,
            "Offline Mesh Standby",
            "Tap Nearby to scan or link"
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            modifier = Modifier
                .weight(1.2f)
                .clickable(onClick = onOpenDiagnostics),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(p2pColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = when {
                            transport.isBleScanning && !transport.isWifiAdapterEnabled -> Icons.Default.BluetoothSearching
                            transport.isWifiAdapterEnabled -> Icons.Default.WifiTethering
                            else -> Icons.Default.WifiOff
                        },
                        contentDescription = null,
                        tint = p2pColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("OFFLINE RADIO", style = MaterialTheme.typography.labelMedium, color = p2pColor)
                }
                Text(
                    text = p2pTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = p2pSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val cloudColor = if (isInternetAvailable) BrandBlue else TextSecondary
        Card(
            modifier = Modifier
                .weight(0.95f)
                .clickable(onClick = onOpenCloudSync),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isInternetAvailable) Icons.Default.CloudDone else Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = cloudColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("AWS SYNC", style = MaterialTheme.typography.labelMedium, color = cloudColor)
                }
                Text(
                    text = if (isInternetAvailable) "Cloud Ready" else "Offline Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (pendingCloudCount > 0) "$pendingCloudCount pending" else "All synced",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pendingCloudCount > 0) WarningAmber else ConnectedGreen,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    accent: Color = BrandIndigo,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SosReportCard(
    report: SosEntity,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (report.priority >= 4 && report.localStatus != LocalDeliveryStatus.RESOLVED) {
            BorderStroke(1.dp, SosRed.copy(alpha = 0.25f))
        } else null,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeverityBadge(report.priority)
                    Text(
                        text = report.category.label.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                Text(
                    text = formatTimestamp(report.createdAtMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = report.description,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val relayPath = report.relayPathList()
            if (relayPath.size > 1 || report.forwardedThroughRelay) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = SubtleSurface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${relayPath.joinToString(" → ")} (${report.reachedDevicesList().size.coerceAtLeast(1)} reached)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = BrandIndigo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${report.senderName ?: report.originDeviceId} • ${report.peopleCount} affected" +
                        if (report.injuredCount > 0) " (${report.injuredCount} injured)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (report.latitude != null && report.longitude != null) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Has GPS",
                        tint = ConnectedGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (report.beaconBroadcasted) {
                    StatusPill(text = "Beacon Broadcast", color = BrandBlue)
                }
                if (report.detectedViaBle) {
                    StatusPill(text = "BLE Detected", color = BrandIndigo)
                }
                StatusPill(
                    text = report.localStatus.displayLabel,
                    color = colorForLocalStatus(report.localStatus)
                )
                if (report.forwardedThroughRelay || report.forwardedToCount > 0) {
                    StatusPill(text = "Forwarded via Relay", color = BrandIndigo)
                }
                StatusPill(
                    text = report.cloudStatus.displayLabel,
                    color = colorForCloudStatus(report.cloudStatus)
                )
                if (report.ackStatus != AckStatus.NONE) {
                    StatusPill(text = report.ackStatus.name, color = ConnectedGreen)
                }
            }
        }
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(vertical = 2.dp)
    )
}

@Composable
fun EmptyPlaceholder(
    title: String,
    subtitle: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(BrandSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WifiTethering,
                    contentDescription = null,
                    tint = BrandIndigo,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

fun formatTimestamp(tsMs: Long): String {
    val sdf = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(tsMs))
}
