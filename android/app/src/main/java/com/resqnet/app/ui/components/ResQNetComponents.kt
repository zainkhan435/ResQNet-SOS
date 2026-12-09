package com.resqnet.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.BleEmergencyDetection
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandPurple
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.DeepPurpleBlueGradient
import com.resqnet.app.ui.theme.InkNavy
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SosRedSoft
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextMuted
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
        actions = { actions() }
    )
}

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadiusDp: Int = 22,
    content: @Composable () -> Unit
) {
    val clickableModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Card(
        modifier = clickableModifier,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(cornerRadiusDp.dp)
    ) {
        content()
    }
}

@Composable
fun GradientBannerCard(
    modifier: Modifier = Modifier,
    brush: Brush = DeepPurpleBlueGradient,
    cornerRadiusDp: Int = 24,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadiusDp.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush)
        ) {
            // Subtle decorative geometric circles matching the reference card aesthetic
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.height * 0.65f,
                    center = Offset(size.width * 0.92f, size.height * 0.15f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.12f, size.height * 0.95f)
                )
            }
            Box(modifier = Modifier.padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
fun CleanSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SubtleSurface,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = TextMuted)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                    cursorBrush = SolidColor(BrandIndigo),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun SegmentedPillRow(
    items: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (key, label) ->
            val selected = key == selectedKey
            Surface(
                color = if (selected) InkNavy else SubtleSurface,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelect(key) }
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun SmoothTrendChartCard(
    reports: List<SosEntity>,
    modifier: Modifier = Modifier
) {
    val buckets = if (reports.isEmpty()) {
        listOf(0f, 0f, 0f, 0f, 0f, 0f)
    } else {
        val sorted = reports.sortedBy { it.createdAtMs }.takeLast(6)
        val padded = List((6 - sorted.size).coerceAtLeast(0)) { 0f } + sorted.map { it.priority.toFloat() }
        padded
    }

    SoftCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Incident Severity Trend", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = if (reports.isEmpty()) "No active alerts recorded" else "Recent ${reports.take(6).size} alert(s) • Scale P1–P5",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                Surface(color = BrandIndigo, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = "${reports.size} SOS",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                val w = size.width
                val h = size.height
                val stepX = w / (buckets.size - 1).coerceAtLeast(1)
                val maxVal = 5f
                val points = buckets.mapIndexed { idx, value ->
                    val normalized = (value / maxVal).coerceIn(0f, 1f)
                    val y = h - (normalized * (h - 16.dp.toPx())) - 8.dp.toPx()
                    Offset(idx * stepX, y)
                }

                val curvePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(BrandIndigo.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
                drawPath(
                    path = curvePath,
                    brush = PrimaryGradient,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                val highlight = points.last()
                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = highlight)
                drawCircle(color = BrandIndigo, radius = 4.dp.toPx(), center = highlight)
            }
        }
    }
}

@Composable
fun CloudSyncRingBanner(
    reports: List<SosEntity>,
    onClick: () -> Unit
) {
    val total = reports.size
    val synced = reports.count { it.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS }
    val ratio = if (total == 0) 1f else synced.toFloat() / total.toFloat()

    GradientBannerCard(
        modifier = Modifier.clickable(onClick = onClick),
        brush = PrimaryGradient,
        cornerRadiusDp = 22
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                Canvas(modifier = Modifier.size(52.dp)) {
                    val stroke = 5.dp.toPx()
                    drawArc(
                        color = Color.White.copy(alpha = 0.25f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(stroke)
                    )
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = (360f * ratio).coerceAtLeast(16f),
                        useCenter = false,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${(ratio * 100).toInt()}%",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text("AWS Cloud Readiness", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    text = if (total == 0) "All quiet • Ready to sync" else "$synced of $total reports synced to DynamoDB & SNS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White
            )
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
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = SosRedSoft)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(SosRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEARBY EMERGENCY DETECTED (${detections.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = SosRed,
                        fontWeight = FontWeight.Bold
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
                text = "Beacon ${top.senderTag} at ${formatTimestamp(top.detectedAtMs)}. " +
                    (autoTransferMessage ?: "Tap below to connect Wi-Fi Direct and receive full SOS."),
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onReceiveNow,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("Receive Complete SOS", fontWeight = FontWeight.SemiBold)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CardSurface,
                    modifier = Modifier
                        .clickable(onClick = onDismissOrView)
                        .align(Alignment.CenterVertically)
                ) {
                    Text(
                        text = "Nearby",
                        color = BrandIndigo,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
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

fun categoryIconAndTint(category: EmergencyCategory, priority: Int): Pair<ImageVector, Color> = when (category) {
    EmergencyCategory.MEDICAL -> Icons.Default.MedicalServices to (if (priority >= 4) SosRed else BrandIndigo)
    EmergencyCategory.FIRE -> Icons.Default.LocalFireDepartment to SosRed
    EmergencyCategory.ACCIDENT -> Icons.Default.CarCrash to WarningAmber
    EmergencyCategory.TRAPPED -> Icons.Default.Warning to SosRed
    EmergencyCategory.SECURITY -> Icons.Default.Security to WarningAmber
    EmergencyCategory.SUPPLIES -> Icons.Default.Inventory2 to BrandBlue
    EmergencyCategory.OTHER -> Icons.Default.NotificationsActive to BrandIndigo
}

@Composable
fun StatTile(
    label: String,
    value: String,
    accent: Color = BrandIndigo,
    modifier: Modifier = Modifier
) {
    SoftCard(modifier = modifier, cornerRadiusDp = 18) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Minimalist borderless row card inspired directly by Screen 1 & Screen 2 list items:
 * Soft rounded icon badge left + crisp title/subtitle center + concise status dot & badge right.
 */
@Composable
fun SosReportCard(
    report: SosEntity,
    onClick: () -> Unit
) {
    val (catIcon, accent) = categoryIconAndTint(report.category, report.priority)
    val isResolved = report.ackStatus == AckStatus.RESOLVED
    val primaryColor = if (isResolved) ConnectedGreen else accent
    val statusText = when {
        report.ackStatus == AckStatus.RESOLVED -> "Resolved"
        report.ackStatus == AckStatus.RESPONDER_ACK -> "Acked"
        report.forwardedThroughRelay || report.forwardedToCount > 0 -> "Relayed"
        report.localStatus == LocalDeliveryStatus.DELIVERED_TO_PEER -> "Delivered"
        report.localStatus == LocalDeliveryStatus.SENDING -> "Sent"
        else -> "Queued"
    }
    val statusColor = when {
        isResolved || report.localStatus.rank >= LocalDeliveryStatus.DELIVERED_TO_PEER.rank -> ConnectedGreen
        report.localStatus == LocalDeliveryStatus.SENDING -> BrandBlue
        else -> WarningAmber
    }
    val relayCount = report.relayPathList().size
    val metaLine = buildString {
        append(report.senderName ?: report.originDeviceId)
        append(" • ")
        append(formatShortTime(report.createdAtMs))
        if (relayCount > 1) append(" • $relayCount hops")
        if (report.cloudStatus == CloudSyncStatus.SYNCED_TO_AWS) append(" • AWS")
    }

    SoftCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        cornerRadiusDp = 20
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(primaryColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(catIcon, contentDescription = null, tint = primaryColor, modifier = Modifier.size(22.dp))
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                val cardTitle = if (report.description.startsWith(report.category.label, ignoreCase = true)) {
                    report.description
                } else {
                    "${report.category.label} • ${report.description}"
                }
                Text(
                    text = cardTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                StatusPill(text = statusText, color = statusColor)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "P${report.priority}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (report.priority >= 4 && !isResolved) SosRed else TextMuted
                )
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
    SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadiusDp = 22) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(BrandSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WifiTethering,
                    contentDescription = null,
                    tint = BrandIndigo,
                    modifier = Modifier.size(24.dp)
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

fun formatShortTime(tsMs: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(tsMs))
}
