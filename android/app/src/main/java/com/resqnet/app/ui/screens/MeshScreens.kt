package com.resqnet.app.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.network.BleDiscoveryManager
import com.resqnet.app.data.network.DiscoveredPeer
import com.resqnet.app.data.network.DiscoveryStatus
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.WifiDirectManager
import com.resqnet.app.ui.components.BleEmergencyDetectedBanner
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.formatTimestamp
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SosRedSoft
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun NearbyDevicesScreen(
    transport: MeshTransportState,
    relayEnabled: Boolean,
    bleEnabled: Boolean,
    onToggleRelay: (Boolean) -> Unit,
    onRefreshEnvironment: () -> Unit,
    onDiscoverPeers: () -> Unit,
    onRefreshPeers: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectP2p: () -> Unit,
    onReceiveDetectedBeacon: () -> Unit,
    onQuickSos: () -> Unit,
    onOpenConnectionDetails: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        onRefreshEnvironment()
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshEnvironment()
        if (WifiDirectManager.missingP2pPermissions(context).isEmpty()) {
            onDiscoverPeers()
        }
    }

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Nearby Devices",
                subtitle = "Automatic BLE Beacons + Wi-Fi Direct",
                onBack = onBack,
                onQuickSos = onQuickSos,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = BrandIndigo)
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
            if (transport.bleDetectedBeacons.isNotEmpty()) {
                item {
                    BleEmergencyDetectedBanner(
                        detections = transport.bleDetectedBeacons,
                        autoTransferMessage = transport.autoTransferMessage,
                        onReceiveNow = onReceiveDetectedBeacon,
                        onDismissOrView = onOpenConnectionDetails
                    )
                }
            }

            // 1. Hardware & Permission Checks
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (transport.isWifiAdapterEnabled) Icons.Default.Wifi else Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = if (transport.isWifiAdapterEnabled) ConnectedGreen else SosRed
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Wi-Fi Direct Radio", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = if (transport.isWifiAdapterEnabled) "ON" else "OFF",
                                color = if (transport.isWifiAdapterEnabled) ConnectedGreen else SosRed
                            )
                        }

                        if (!transport.isWifiAdapterEnabled) {
                            Text(
                                text = "Wi-Fi must be switched ON to receive complete SOS messages via Wi-Fi Direct.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { openWifiSettingsPanel(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Open Wi-Fi Panel")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = BrandIndigo)
                                Spacer(Modifier.width(8.dp))
                                Text("BLE Emergency Monitor", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = when {
                                    !transport.bleSupported -> "UNSUPPORTED"
                                    !transport.isBluetoothEnabled -> "BT OFF"
                                    transport.isBleScanning -> "ACTIVE"
                                    else -> "READY"
                                },
                                color = when {
                                    transport.isBleScanning -> ConnectedGreen
                                    !transport.isBluetoothEnabled -> WarningAmber
                                    else -> BrandIndigo
                                }
                            )
                        }

                        if (transport.bleSupported && !transport.isBluetoothEnabled) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Enable Bluetooth for Auto BLE Alerts", color = BrandIndigo)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = BrandIndigo)
                                Spacer(Modifier.width(8.dp))
                                Text("Nearby Permissions", style = MaterialTheme.typography.titleMedium)
                            }
                            val allGranted = transport.hasP2pPermissions && (!bleEnabled || transport.hasBlePermissions)
                            StatusPill(
                                text = if (allGranted) "GRANTED" else "ACTION NEEDED",
                                color = if (allGranted) ConnectedGreen else WarningAmber
                            )
                        }

                        if (!transport.hasP2pPermissions || (bleEnabled && !transport.hasBlePermissions)) {
                            Button(
                                onClick = {
                                    val req = (WifiDirectManager.missingRecommendedPermissions(context) +
                                        BleDiscoveryManager.missingBlePermissions(context)).distinct()
                                    permLauncher.launch(req.toTypedArray())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Grant Nearby & BLE Permissions")
                            }
                        }

                        if (!transport.isLocationServiceEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                        "Location Services required by Android for discovery"
                                    } else {
                                        "System Location OFF (recommended on some devices)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) WarningAmber else TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { openLocationSettings(context) }, shape = RoundedCornerShape(12.dp)) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandIndigo)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Location", color = BrandIndigo)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Multi-hop Relay Participation Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = BrandIndigo)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Multi-Hop A → B → C Relay", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Automatically forwards unseen SOS/ACK & re-broadcasts BLE beacon",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(checked = relayEnabled, onCheckedChange = onToggleRelay)
                    }
                }
            }

            // 3. Discovery Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (transport.isDiscovering) BrushWarning() else PrimaryGradient)
                            .clickable {
                                onRefreshEnvironment()
                                if (WifiDirectManager.missingP2pPermissions(context).isNotEmpty()) {
                                    permLauncher.launch(
                                        (WifiDirectManager.missingRecommendedPermissions(context) +
                                            BleDiscoveryManager.missingBlePermissions(context)).distinct().toTypedArray()
                                    )
                                } else if (transport.isDiscovering) {
                                    onStopDiscovery()
                                } else {
                                    onDiscoverPeers()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (transport.discoveryStatus == DiscoveryStatus.SCANNING) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp), color = Color.White)
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, tint = Color.White)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (transport.isDiscovering) "Stop Scan" else "Discover Peers",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onRefreshEnvironment()
                            if (WifiDirectManager.missingP2pPermissions(context).isNotEmpty()) {
                                permLauncher.launch(WifiDirectManager.missingRecommendedPermissions(context).toTypedArray())
                            } else {
                                onRefreshPeers()
                            }
                        },
                        modifier = Modifier.height(50.dp),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = BrandIndigo)
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh", color = BrandIndigo)
                    }
                }
            }

            // 4. Connection Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = if (transport.isTcpReady) BorderStroke(1.5.dp, ConnectedGreen) else null,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    transport.isTcpReady -> "TCP Linked (${transport.tcpConnectedPeers.size} peer)"
                                    transport.isGroupFormed -> "P2P Group Active (${transport.role.name})"
                                    else -> "Standby — No Peer Linked"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (transport.isTcpReady) ConnectedGreen else TextPrimary
                            )
                            Text(
                                text = transport.autoTransferMessage ?: transport.lastTransportEvent,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (transport.isGroupFormed) {
                                OutlinedButton(
                                    onClick = onDisconnectP2p,
                                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Disconnect", color = SosRed)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenConnectionDetails,
                                border = BorderStroke(1.dp, CardBorder),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Session", color = BrandIndigo)
                            }
                        }
                    }
                }
            }

            // 5. Error Card with Retry
            if (!transport.lastError.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SosRedSoft),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SosRed)
                                Spacer(Modifier.width(8.dp))
                                Text("Wi-Fi Direct Notice", style = MaterialTheme.typography.titleMedium, color = SosRed)
                            }
                            Text(transport.lastError, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onRefreshPeers,
                                    colors = ButtonDefaults.buttonColors(containerColor = SosRed),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Retry Discovery")
                                }
                                OutlinedButton(
                                    onClick = { openLocationSettings(context) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Location", color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle("Wi-Fi Direct Peers (${transport.discoveredPeers.size})")
            }

            if (transport.discoveredPeers.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = if (transport.isDiscovering) "Scanning Nearby Devices..." else "No Wi-Fi Direct Peers Found",
                        subtitle = "Android requires participating phones to keep Wi-Fi ON; if prompted by the system for a Wi-Fi Direct invitation, tap Accept once."
                    )
                }
            } else {
                items(transport.discoveredPeers, key = { it.deviceAddress }) { peer ->
                    PeerCard(
                        peer = peer,
                        onConnect = { onConnectPeer(peer.deviceAddress) },
                        onDisconnect = onDisconnectP2p
                    )
                }
            }

            if (bleEnabled) {
                item {
                    SectionTitle("BLE Nearby Radar (${transport.blePeers.size})")
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = BrandBlue)
                                Spacer(Modifier.width(8.dp))
                                Text(transport.bleStatusMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            if (transport.bleSupported && transport.isBluetoothEnabled && !transport.hasBlePermissions) {
                                OutlinedButton(
                                    onClick = {
                                        permLauncher.launch(BleDiscoveryManager.missingBlePermissions(context).toTypedArray())
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Enable BLE Permission", color = BrandIndigo)
                                }
                            }
                            transport.blePeers.forEach { ble ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (ble.isEmergencyBeacon) {
                                                "🚨 ${ble.categoryLabel ?: "SOS"} [P${ble.priority}] • ${ble.senderTag}"
                                            } else {
                                                "${ble.deviceName} (${ble.senderTag.ifBlank { ble.deviceAddress }})"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (ble.isEmergencyBeacon) FontWeight.Bold else FontWeight.Normal,
                                            color = if (ble.isEmergencyBeacon) SosRed else TextPrimary
                                        )
                                    }
                                    StatusPill(
                                        text = "${ble.rssi} dBm",
                                        color = if (ble.isEmergencyBeacon) SosRed else BrandIndigo
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrushWarning() = androidx.compose.ui.graphics.Brush.linearGradient(
    listOf(WarningAmber, Color(0xFFB45309))
)

@Composable
private fun PeerCard(
    peer: DiscoveredPeer,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = peer.statusLabel == "Connected"
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (isConnected) BorderStroke(1.5.dp, ConnectedGreen) else null,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(peer.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(peer.deviceAddress, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                StatusPill(
                    text = peer.statusLabel,
                    color = if (isConnected) ConnectedGreen else BrandIndigo
                )
            }
            Spacer(Modifier.width(8.dp))
            if (isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Disconnect", color = SosRed)
                }
            } else {
                Button(
                    onClick = onConnect,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Connect")
                }
            }
        }
    }
}

@Composable
fun WifiDirectConnectionScreen(
    transport: MeshTransportState,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenNearby: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Wi-Fi Direct & TCP Link",
                subtitle = "Port 8888 Multi-Client Session",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = BrandIndigo)
                    }
                }
            )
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
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = if (transport.isTcpReady) BorderStroke(1.5.dp, ConnectedGreen) else null,
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Group & TCP Topology", style = MaterialTheme.typography.titleLarge)
                    InfoRow("Wi-Fi Adapter", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                    InfoRow("Group Formed", if (transport.isGroupFormed) "YES" else "NO")
                    InfoRow("P2P Role", transport.role.name)
                    InfoRow("Group Owner IP", transport.groupOwnerIp ?: "Not assigned")
                    InfoRow("TCP Server (8888)", if (transport.tcpServerListening) "LISTENING" else "INACTIVE")
                    InfoRow("Active TCP Sockets", "${transport.tcpConnectedPeers.size}")
                    InfoRow("Last Event", transport.lastTransportEvent)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Info")
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.LinkOff, contentDescription = null, tint = SosRed)
                    Spacer(Modifier.width(6.dp))
                    Text("Disconnect", color = SosRed)
                }
            }

            SectionTitle("Connected TCP Peers (${transport.tcpConnectedPeers.size})")
            if (transport.tcpConnectedPeers.isEmpty()) {
                EmptyPlaceholder(
                    title = "No Active TCP Peer Socket",
                    subtitle = "Link Device A & C with Device B via Nearby Devices. Group Clients connect automatically to port 8888."
                )
                OutlinedButton(
                    onClick = onOpenNearby,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Go to Nearby Devices", color = BrandIndigo)
                }
            } else {
                transport.tcpConnectedPeers.forEach { tcpPeer ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                tcpPeer.displayName ?: "Peer (${tcpPeer.remoteIp})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text("Device ID: ${tcpPeer.deviceId ?: "HELLO pending"}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            Text("Remote IP: ${tcpPeer.remoteIp}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NetworkStatusScreen(
    transport: MeshTransportState,
    isOnline: Boolean,
    events: List<PeerEventEntity>,
    onOpenNearby: () -> Unit,
    onOpenConnection: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Network & Relay Telemetry",
                subtitle = "BLE + Wi-Fi Direct + AWS Backhaul",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = BrandIndigo)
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Sent", transport.packetsSent.toString(), BrandIndigo, Modifier.weight(1f))
                    StatTile("Received", transport.packetsReceived.toString(), ConnectedGreen, Modifier.weight(1f))
                    StatTile("Relayed", transport.packetsForwarded.toString(), BrandBlue, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoRow("This Device", transport.thisDeviceName.ifBlank { "Android Device" })
                        InfoRow("Wi-Fi Adapter", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                        InfoRow("P2P Peers Found", "${transport.discoveredPeers.size}")
                        InfoRow("TCP Sockets", "${transport.tcpConnectedPeers.size}")
                        InfoRow("BLE Monitor", transport.bleStatusMessage)
                        InfoRow("Internet Backhaul", if (isOnline) "Reachable (AWS Ready)" else "Offline")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onOpenNearby,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Nearby") }
                    OutlinedButton(onClick = onOpenConnection, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("TCP Link", color = BrandIndigo)
                    }
                    OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                        Text("Diagnostics", color = BrandIndigo)
                    }
                }
            }

            item { SectionTitle("Recent Relay & Beacon Events") }

            if (events.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No Transport Events Logged",
                        subtitle = "Send, detect BLE beacons, or relay an SOS/ACK to see live packet events."
                    )
                }
            } else {
                items(events.take(25), key = { it.rowId }) { ev ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.direction, style = MaterialTheme.typography.labelMedium, color = BrandIndigo)
                                Text(formatTimestamp(ev.timestampMs), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            Text(ev.summary, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Peer: ${ev.peerAddressOrName}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}
