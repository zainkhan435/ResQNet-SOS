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
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.NavyBorder
import com.resqnet.app.ui.theme.NavySurface
import com.resqnet.app.ui.theme.NavySurfaceElevated
import com.resqnet.app.ui.theme.ResponderSky
import com.resqnet.app.ui.theme.SosRed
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
            containerColor = NavySurface,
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
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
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
        else -> ResponderSky
    }
    StatusPill(text = "P$priority ${SeverityCalculator.labelForPriority(priority)}", color = color)
}

fun colorForLocalStatus(status: LocalDeliveryStatus): Color = when (status) {
    LocalDeliveryStatus.CREATED -> WarningAmber
    LocalDeliveryStatus.QUEUED -> WarningAmber
    LocalDeliveryStatus.SENDING -> ResponderSky
    LocalDeliveryStatus.DELIVERED_TO_PEER -> ConnectedGreen
    LocalDeliveryStatus.ACKNOWLEDGED -> ConnectedGreen
    LocalDeliveryStatus.RESOLVED -> ConnectedGreen
}

fun colorForCloudStatus(status: CloudSyncStatus): Color = when (status) {
    CloudSyncStatus.PENDING -> WarningAmber
    CloudSyncStatus.SYNCING -> ResponderSky
    CloudSyncStatus.SYNCED_TO_AWS -> ConnectedGreen
    CloudSyncStatus.FAILED -> SosRed
}

/**
 * Strictly separates Wi-Fi Direct peer readiness from Internet/AWS connectivity
 * so the dashboard never misleads the user into thinking a peer is connected merely
 * because mobile data or a router has internet.
 */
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
            "Wi-Fi Direct Connected (${transport.tcpConnectedPeers.size} peer)",
            "TCP port 8888 active • ${transport.role.name}"
        )
        transport.isGroupFormed -> Triple(
            WarningAmber,
            "P2P Group Formed (${transport.role.name})",
            "Establishing TCP socket channel on port 8888..."
        )
        !transport.isWifiAdapterEnabled -> Triple(
            SosRed,
            "Wi-Fi Adapter Disabled",
            "Turn Wi-Fi ON for offline peer discovery"
        )
        !transport.hasP2pPermissions -> Triple(
            WarningAmber,
            "P2P Permission Required",
            "Grant Nearby Wi-Fi / Location permission"
        )
        transport.discoveryStatus == DiscoveryStatus.SCANNING ||
            transport.discoveryStatus == DiscoveryStatus.ACTIVE -> Triple(
            ResponderSky,
            "Discovering Nearby Peers...",
            "${transport.discoveredPeers.size} device(s) seen so far"
        )
        transport.lastError != null -> Triple(
            SosRed,
            "Wi-Fi Direct Needs Attention",
            transport.lastError
        )
        else -> Triple(
            WarningAmber,
            "Wi-Fi Direct Standby (0 Peers Connected)",
            "Tap Nearby Devices to discover & link phones"
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            modifier = Modifier
                .weight(1.25f)
                .clickable(onClick = onOpenDiagnostics),
            colors = CardDefaults.cardColors(containerColor = NavySurfaceElevated),
            border = BorderStroke(1.dp, p2pColor.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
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
                    Spacer(Modifier.width(6.dp))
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

        val cloudColor = if (isInternetAvailable) ResponderSky else TextSecondary
        Card(
            modifier = Modifier
                .weight(0.95f)
                .clickable(onClick = onOpenCloudSync),
            colors = CardDefaults.cardColors(containerColor = NavySurface),
            border = BorderStroke(1.dp, NavyBorder),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    text = if (isInternetAvailable) "Internet Ready" else "No Internet",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (pendingCloudCount > 0) {
                        "$pendingCloudCount queued for sync"
                    } else {
                        "Queue synced / idle"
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
    accent: Color = ResponderSky,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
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
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(
            1.dp,
            if (report.priority >= 4 && report.localStatus != LocalDeliveryStatus.RESOLVED) {
                SosRed.copy(alpha = 0.55f)
            } else {
                NavyBorder
            }
        ),
        shape = RoundedCornerShape(14.dp)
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

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val relayNote = buildString {
                    append(report.senderName ?: report.originDeviceId)
                    append(" • ")
                    append("${report.peopleCount} affected")
                    if (report.injuredCount > 0) append(" (${report.injuredCount} injured)")
                    if (report.hopCount > 0) append(" • Hop ${report.hopCount}")
                }
                Text(
                    text = relayNote,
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
                    text = "P2P: ${report.localStatus.displayLabel}",
                    color = colorForLocalStatus(report.localStatus)
                )
                StatusPill(
                    text = "AWS: ${report.cloudStatus.displayLabel}",
                    color = colorForCloudStatus(report.cloudStatus)
                )
                if (report.ackStatus != AckStatus.NONE) {
                    StatusPill(
                        text = report.ackStatus.name,
                        color = ConnectedGreen
                    )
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
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
        shape = RoundedCornerShape(14.dp)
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
                tint = TextSecondary,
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
