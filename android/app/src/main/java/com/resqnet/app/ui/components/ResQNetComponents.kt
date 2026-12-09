package com.resqnet.app.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WifiTethering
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.network.DiscoveryStatus
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TealPrimary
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
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = CardSurface,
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
        actions = { actions() }
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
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
        else -> TealPrimary
    }
    StatusPill(text = "P$priority ${SeverityCalculator.labelForPriority(priority)}", color = color)
}

fun colorForLocalStatus(status: LocalDeliveryStatus): Color = when (status) {
    LocalDeliveryStatus.CREATED -> WarningAmber
    LocalDeliveryStatus.QUEUED -> WarningAmber
    LocalDeliveryStatus.SENDING -> TealPrimary
    LocalDeliveryStatus.DELIVERED_TO_PEER -> ConnectedGreen
    LocalDeliveryStatus.ACKNOWLEDGED -> ConnectedGreen
    LocalDeliveryStatus.RESOLVED -> ConnectedGreen
}

fun colorForCloudStatus(status: CloudSyncStatus): Color = when (status) {
    CloudSyncStatus.PENDING -> WarningAmber
    CloudSyncStatus.SYNCING -> TealPrimary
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
        transport.isTcpReady -> Triple(
            ConnectedGreen,
            "Wi-Fi Direct Linked (${transport.tcpConnectedPeers.size} peer)",
            "TCP 8888 active • ${transport.role.name}"
        )
        transport.isGroupFormed -> Triple(
            WarningAmber,
            "P2P Group Active (${transport.role.name})",
            "Opening TCP socket on port 8888..."
        )
        !transport.isWifiAdapterEnabled -> Triple(
            SosRed,
            "Wi-Fi Disabled",
            "Enable Wi-Fi for offline SOS relay"
        )
        !transport.hasP2pPermissions -> Triple(
            WarningAmber,
            "Permission Needed",
            "Grant Nearby Wi-Fi permission"
        )
        transport.discoveryStatus == DiscoveryStatus.SCANNING ||
            transport.discoveryStatus == DiscoveryStatus.ACTIVE -> Triple(
            TealPrimary,
            "Scanning Nearby Peers...",
            "${transport.discoveredPeers.size} Wi-Fi Direct • ${transport.blePeers.size} BLE"
        )
        transport.lastError != null -> Triple(
            SosRed,
            "P2P Attention Needed",
            transport.lastError
        )
        else -> Triple(
            WarningAmber,
            "Offline P2P Ready (0 Linked)",
            "Tap Nearby to connect phones"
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
            border = BorderStroke(1.dp, p2pColor.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(p2pColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = if (transport.isWifiAdapterEnabled) Icons.Default.WifiTethering else Icons.Default.WifiOff,
                        contentDescription = null,
                        tint = p2pColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "OFFLINE P2P",
                        style = MaterialTheme.typography.labelMedium,
                        color = p2pColor
                    )
                }
                Text(
                    text = p2pTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 2,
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

        val cloudColor = if (isInternetAvailable) TealPrimary else TextSecondary
        Card(
            modifier = Modifier
                .weight(0.95f)
                .clickable(onClick = onOpenCloudSync),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(16.dp)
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
                    Text(
                        text = "AWS CLOUD",
                        style = MaterialTheme.typography.labelMedium,
                        color = cloudColor
                    )
                }
                Text(
                    text = if (isInternetAvailable) "Internet Ready" else "Offline Mode",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (pendingCloudCount > 0) {
                        "$pendingCloudCount queued for sync"
                    } else {
                        "All reports synced"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (pendingCloudCount > 0) WarningAmber else TextSecondary,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    accent: Color = TealPrimary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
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
        border = BorderStroke(
            1.dp,
            if (report.priority >= 4 && report.localStatus != LocalDeliveryStatus.RESOLVED) {
                SosRed.copy(alpha = 0.45f)
            } else {
                CardBorder
            }
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = SubtleSurface,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Relay: ${relayPath.joinToString(" → ")} (${report.reachedDevicesList().size.coerceAtLeast(1)} reached)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TealPrimary,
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
                StatusPill(
                    text = report.localStatus.displayLabel,
                    color = colorForLocalStatus(report.localStatus)
                )
                if (report.forwardedThroughRelay || report.forwardedToCount > 0) {
                    StatusPill(text = "Forwarded via Relay", color = TealPrimary)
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
        modifier = modifier.padding(vertical = 4.dp)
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
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.WifiTethering,
                contentDescription = null,
                tint = TealPrimary,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(10.dp))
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
