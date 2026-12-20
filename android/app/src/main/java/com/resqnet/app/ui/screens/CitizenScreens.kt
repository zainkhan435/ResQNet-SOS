package com.resqnet.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import com.resqnet.app.ResQNetFlutterActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.GradientBannerCard
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SegmentedPillRow
import com.resqnet.app.ui.components.SoftCard
import com.resqnet.app.ui.components.SosReportCard
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.DeepPurpleBlueGradient
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextMuted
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
    val context = LocalContext.current
    var homeTab by remember { mutableStateOf("ALL") }

    val pendingCloudCount = reports.count {
        it.cloudStatus == CloudSyncStatus.PENDING || it.cloudStatus == CloudSyncStatus.FAILED
    }
    val bleResqnetCount = transport.blePeers.size
    val p2pPeersCount = transport.discoveredPeers.size
    val nearbyTotal = (bleResqnetCount + p2pPeersCount).coerceAtLeast(transport.bleDetectedBeacons.size)
    val heroPeerSummary = when {
        bleResqnetCount > 0 -> "$bleResqnetCount ResQNet BLE  •  ${transport.tcpConnectedPeers.size} Linked"
        p2pPeersCount > 0 -> "$p2pPeersCount P2P Found  •  ${transport.tcpConnectedPeers.size} Linked"
        else -> "0 Nearby  •  ${transport.tcpConnectedPeers.size} Linked"
    }

    val tabReports = remember(reports, homeTab, settings.role) {
        val base = when (homeTab) {
            "ACTIVE" -> reports.filter { it.ackStatus != AckStatus.RESOLVED }
            "RELAYED" -> reports.filter { it.forwardedThroughRelay || it.forwardedToCount > 0 || it.hopCount > 1 }
            else -> reports
        }
        if (settings.role == UserRole.RESPONDER) {
            base.sortedWith(compareByDescending<SosEntity> { it.ackStatus == AckStatus.NONE }.thenByDescending { it.priority })
        } else {
            base
        }
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Minimalist Reference Header Bar (Role pill left, Diagnostics + Avatar right)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = SubtleSurface,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                val next = if (settings.role == UserRole.CITIZEN) UserRole.RESPONDER else UserRole.CITIZEN
                                onSwitchRole(next)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (transport.isTcpReady) ConnectedGreen else BrandIndigo)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = settings.role.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = BrandSoft,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    context.startActivity(Intent(context, ResQNetFlutterActivity::class.java))
                                }
                        ) {
                            Text(
                                text = "Disaster UI",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandIndigo,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Diagnostics", tint = TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(PrimaryGradient)
                                .clickable(onClick = onOpenCloudSync),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = "Cloud & Identity", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Screen 1 Greeting ("Hello, <Name>!")
            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Hello, ${settings.displayName}!",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            transport.bleDetectedBeacons.isNotEmpty() ->
                                "Urgent: Nearby emergency beacon detected"
                            transport.isBleScanning && transport.isWifiAdapterEnabled ->
                                "BLE auto-alert active • Wi-Fi Direct ready"
                            transport.isWifiAdapterEnabled ->
                                "Wi-Fi Direct ready • Multi-hop relay ${if (settings.autoForwardEnabled) "ON" else "OFF"}"
                            else ->
                                "Offline storage active • Enable Wi-Fi for P2P transfer"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // Screen 1 Filter Pill Tabs
            item {
                SegmentedPillRow(
                    items = listOf(
                        "ALL" to "Overview",
                        "ACTIVE" to "Active (${reports.count { it.ackStatus != AckStatus.RESOLVED }})",
                        "RELAYED" to "Relayed (${reports.count { it.forwardedThroughRelay || it.hopCount > 1 }})"
                    ),
                    selectedKey = homeTab,
                    onSelect = { homeTab = it }
                )
            }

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

            // Screen 2 Hero Gradient Status Card + 3-Button Action Row
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GradientBannerCard(brush = DeepPurpleBlueGradient) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "RESQNET • ${settings.deviceId}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Surface(
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Bluetooth, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                transport.activeBroadcastBeaconCount > 0 && transport.isBleAdvertising -> "SOS BEACON TX"
                                                transport.isBleScanning -> "BLE MONITOR ON"
                                                !transport.isBluetoothEnabled -> "BT OFF"
                                                else -> "BLE STANDBY"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            Text(
                                text = heroPeerSummary,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        transport.isTcpReady -> "Wi-Fi Direct TCP 8888 Connected"
                                        transport.isGroupFormed -> "P2P Group Active (${transport.role.name})"
                                        transport.isWifiAdapterEnabled -> "Wi-Fi Direct Standby"
                                        else -> "Wi-Fi Adapter Off"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = if (isOnline) {
                                        if (pendingCloudCount == 0) "AWS Synced" else "AWS: $pendingCloudCount pending"
                                    } else {
                                        "Offline ($pendingCloudCount queued)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Screen 2 Action Row: Wide SOS Pill + Clean Square Action Tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clickable(onClick = onCreateSos),
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(SosGradient)
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Send Emergency SOS",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        SoftCard(
                            modifier = Modifier.size(54.dp),
                            onClick = onOpenNearby,
                            cornerRadiusDp = 16
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.WifiTethering,
                                    contentDescription = "Nearby Devices",
                                    tint = if (nearbyTotal > 0) ConnectedGreen else BrandIndigo
                                )
                            }
                        }

                        SoftCard(
                            modifier = Modifier.size(54.dp),
                            onClick = onOpenCloudSync,
                            cornerRadiusDp = 16
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (pendingCloudCount > 0) Icons.Default.CloudUpload else Icons.Default.CloudDone,
                                    contentDescription = "AWS Cloud Sync",
                                    tint = if (pendingCloudCount > 0) WarningAmber else BrandBlue
                                )
                            }
                        }
                    }
                }
            }

            // Recent Activity Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle(
                        if (settings.role == UserRole.RESPONDER) "Emergency Queue" else "Recent Reports"
                    )
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandIndigo,
                        modifier = Modifier.clickable(onClick = onOpenHistory)
                    )
                }
            }

            if (tabReports.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "All Clear",
                        subtitle = "BLE auto-detection runs quietly in the background. Tap Send Emergency SOS whenever help is needed."
                    )
                }
            } else {
                items(tabReports.take(8), key = { it.id }) { report ->
                    SosReportCard(report = report, onClick = { onOpenReportDetails(report.id) })
                }
            }
        }
    }
}

/**
 * Screen 5 Reference ("Create New Task"):
 * Gradient curved/layered top header containing title, quick SOS summary input & GPS confirmation row,
 * flowing into a sleek rounded-top white bottom sheet for steppers, priority, category & red CTA.
 */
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepPurpleBlueGradient)
    ) {
        // Subtle circles inside gradient header matching Screen 5
        Canvas(modifier = Modifier.fillMaxWidth().height(260.dp)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = 90.dp.toPx(),
                center = Offset(size.width * 0.88f, 36.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = 70.dp.toPx(),
                center = Offset(size.width * 0.14f, 170.dp.toPx())
            )
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Top Gradient Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = "Create Emergency SOS",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Surface(
                        color = if (selectedPriority >= 4) SosRed else Color.White.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "P$selectedPriority",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Clean underline white input matching Screen 5 "Design Meetings" header field
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Emergency Summary",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        if (description.isEmpty()) {
                            Text(
                                text = "What happened? (optional — e.g. Trapped on 2nd floor)",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        }
                        BasicTextField(
                            value = description,
                            onValueChange = { description = it.take(1000) },
                            textStyle = MaterialTheme.typography.titleLarge.copy(color = Color.White),
                            cursorBrush = SolidColor(Color.White),
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.28f))
                }

                // Compact Location row inside gradient header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { if (includeLocation) onOpenLocationConfirmation(activeLocation) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when {
                                    !includeLocation -> "Location omitted"
                                    activeLocation != null ->
                                        "${"%.5f".format(activeLocation!!.lat)}, ${"%.5f".format(activeLocation!!.lng)}"
                                    !hasLocationPermission() -> "Tap to confirm or enter coordinates"
                                    else -> "Verify / edit GPS coordinates"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Switch(
                        checked = includeLocation,
                        onCheckedChange = { includeLocation = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BrandIndigo,
                            checkedTrackColor = Color.White
                        )
                    )
                }
            }

            // Rounded-Top Pure White Sheet overlapping bottom
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                color = CardSurface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Affected / Injured row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompactCounterPill(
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
                        CompactCounterPill(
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

                    // Category Pill Tags (Borderless soft surface matching Screen 5)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Category", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmergencyCategory.primaryFormCategories().forEach { cat ->
                                val selected = cat == selectedCategory
                                Surface(
                                    color = if (selected) SosRed else SubtleSurface,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            selectedCategory = cat
                                            recomputeSuggestedPriority(cat, peopleCount, injuredCount)
                                        }
                                ) {
                                    Text(
                                        text = cat.label,
                                        color = if (selected) Color.White else TextSecondary,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Priority Pill Tags
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Severity Priority", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 4, 3, 2, 1).forEach { prio ->
                                val selected = selectedPriority == prio
                                Surface(
                                    color = when {
                                        selected && prio >= 4 -> SosRed
                                        selected -> BrandIndigo
                                        else -> SubtleSurface
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            customPriorityChosen = true
                                            selectedPriority = prio
                                        }
                                ) {
                                    Text(
                                        text = "P$prio ${SeverityCalculator.labelForPriority(prio)}",
                                        color = if (selected) Color.White else TextSecondary,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Minimalist Optional S3 Photo Row
                    Surface(
                        color = SubtleSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { imagePicker.launch("image/*") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (attachmentUri != null) "Scene photo attached (uploads to S3)" else "Attach optional photo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (attachmentUri != null) ConnectedGreen else TextSecondary
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    // Full-Rounded Red Pill CTA matching Screen 5 bottom button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(999.dp))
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
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (submitting) "Broadcasting..." else "Broadcast Emergency SOS",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactCounterPill(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = SubtleSurface,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease", tint = TextPrimary, modifier = Modifier.size(18.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value.toString(), style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            IconButton(onClick = onIncrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Increase", tint = BrandIndigo, modifier = Modifier.size(18.dp))
            }
        }
    }
}
