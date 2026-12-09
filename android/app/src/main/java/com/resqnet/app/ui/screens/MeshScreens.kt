package com.resqnet.app.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.network.BleDiscoveryManager
import com.resqnet.app.data.network.DiscoveredPeer
import com.resqnet.app.data.network.DiscoveryStatus
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.WifiDirectManager
import com.resqnet.app.ui.components.EmptyPlaceholder
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.StatTile
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.components.formatTimestamp
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SosRedSoft
import com.resqnet.app.ui.theme.TealPrimary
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
                subtitle = "Wi-Fi Direct P2P + Optional BLE Radar",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = TealPrimary)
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
            // 1. Hardware & Permission Checks
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(
                        1.dp,
                        if (transport.isWifiAdapterEnabled && transport.hasP2pPermissions) CardBorder else WarningAmber.copy(alpha = 0.6f)
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text("Wi-Fi Adapter", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = if (transport.isWifiAdapterEnabled) "ON" else "OFF",
                                color = if (transport.isWifiAdapterEnabled) ConnectedGreen else SosRed
                            )
                        }

                        if (!transport.isWifiAdapterEnabled) {
                            Text(
                                text = "Wi-Fi must be switched ON for Wi-Fi Direct. Android does not allow silent Wi-Fi enabling.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { openWifiSettingsPanel(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = Color.White)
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
                                Icon(Icons.Default.Security, contentDescription = null, tint = TealPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("P2P Permissions", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = if (transport.hasP2pPermissions) "GRANTED" else "REQUIRED",
                                color = if (transport.hasP2pPermissions) ConnectedGreen else WarningAmber
                            )
                        }

                        if (!transport.hasP2pPermissions) {
                            Button(
                                onClick = {
                                    val req = (WifiDirectManager.missingRecommendedPermissions(context) +
                                        if (bleEnabled) BleDiscoveryManager.missingBlePermissions(context) else emptyList()).distinct()
                                    permLauncher.launch(req.toTypedArray())
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                            ) {
                                Text("Grant Nearby Permissions")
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
                                        "Location Services required on Android < 13"
                                    } else {
                                        "System Location is OFF (recommended for P2P)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) WarningAmber else TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { openLocationSettings(context) }) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = TealPrimary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Location", color = TealPrimary)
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
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Participate in A → B → C Relay", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Automatically stores & forwards unseen SOS/ACK between linked phones",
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
                    Button(
                        onClick = {
                            onRefreshEnvironment()
                            if (WifiDirectManager.missingP2pPermissions(context).isNotEmpty()) {
                                permLauncher.launch(WifiDirectManager.missingRecommendedPermissions(context).toTypedArray())
                            } else if (transport.isDiscovering) {
                                onStopDiscovery()
                            } else {
                                onDiscoverPeers()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (transport.isDiscovering) WarningAmber else TealPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (transport.discoveryStatus == DiscoveryStatus.SCANNING) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp), color = Color.White)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (transport.isDiscovering) "Stop Scan" else "Discover Peers")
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
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TealPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh", color = TealPrimary)
                    }
                }
            }

            // 4. Connection Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, if (transport.isTcpReady) ConnectedGreen else CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    transport.isTcpReady -> "TCP Connected (${transport.tcpConnectedPeers.size} peer)"
                                    transport.isGroupFormed -> "P2P Group Active (${transport.role.name})"
                                    else -> "Standby — No Peer Linked"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (transport.isTcpReady) ConnectedGreen else TextPrimary
                            )
                            Text(
                                text = transport.lastTransportEvent,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (transport.isGroupFormed) {
                                OutlinedButton(
                                    onClick = onDisconnectP2p,
                                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.6f))
                                ) {
                                    Text("Disconnect", color = SosRed)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenConnectionDetails,
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Text("Session", color = TealPrimary)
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
                        border = BorderStroke(1.dp, SosRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SosRed)
                                Spacer(Modifier.width(8.dp))
                                Text("Wi-Fi Direct Attention Needed", style = MaterialTheme.typography.titleMedium, color = SosRed)
                            }
                            Text(transport.lastError, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onRefreshPeers,
                                    colors = ButtonDefaults.buttonColors(containerColor = SosRed)
                                ) {
                                    Text("Retry Discovery")
                                }
                                OutlinedButton(
                                    onClick = { openLocationSettings(context) },
                                    border = BorderStroke(1.dp, CardBorder)
                                ) {
                                    Text("Location Settings", color = TextPrimary)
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
                        title = if (transport.isDiscovering) "Scanning for Nearby Phones..." else "No Wi-Fi Direct Peers Yet",
                        subtitle = "Open Nearby Devices on all participating phones (A, B, C) with Wi-Fi ON and tap Discover Peers."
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

            // 6. Optional BLE Radar Section
            if (bleEnabled) {
                item {
                    SectionTitle("BLE Discovery Radar (${transport.blePeers.size})")
                }
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, tint = TealPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(transport.bleStatusMessage, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            if (transport.bleSupported && transport.isBluetoothEnabled && !transport.hasBlePermissions) {
                                OutlinedButton(
                                    onClick = {
                                        permLauncher.launch(BleDiscoveryManager.missingBlePermissions(context).toTypedArray())
                                    }
                                ) {
                                    Text("Enable BLE Scan Permission")
                                }
                            }
                            transport.blePeers.forEach { ble ->
                                InfoRow("${ble.deviceName} (${ble.deviceAddress})", "${ble.rssi} dBm")
                            }
                        }
                    }
                }
            }
        }
    }
}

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
        border = BorderStroke(1.dp, if (isConnected) ConnectedGreen else CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(peer.deviceName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(peer.deviceAddress, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(6.dp))
                StatusPill(
                    text = peer.statusLabel,
                    color = if (isConnected) ConnectedGreen else TealPrimary
                )
            }
            Spacer(Modifier.width(8.dp))
            if (isConnected) {
                OutlinedButton(
                    onClick = onDisconnect,
                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Disconnect", color = SosRed)
                }
            } else {
                Button(
                    onClick = onConnect,
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    shape = RoundedCornerShape(10.dp)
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
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = TealPrimary)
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
                border = BorderStroke(1.dp, if (transport.isTcpReady) ConnectedGreen else CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh Info")
                }
                OutlinedButton(
                    onClick = onDisconnect,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, SosRed.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp)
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
                    subtitle = "Pair Device A & C with Device B (Group Owner) via Nearby Devices. Group Clients connect automatically to port 8888."
                )
                OutlinedButton(
                    onClick = onOpenNearby,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Text("Go to Nearby Devices", color = TealPrimary)
                }
            } else {
                transport.tcpConnectedPeers.forEach { tcpPeer ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                subtitle = "Offline P2P + AWS Backhaul",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = TealPrimary)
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
                    StatTile("Sent", transport.packetsSent.toString(), TealPrimary, Modifier.weight(1f))
                    StatTile("Received", transport.packetsReceived.toString(), ConnectedGreen, Modifier.weight(1f))
                    StatTile("Relayed", transport.packetsForwarded.toString(), WarningAmber, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoRow("This Device", transport.thisDeviceName.ifBlank { "Android Device" })
                        InfoRow("Wi-Fi Adapter", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                        InfoRow("P2P Peers Found", "${transport.discoveredPeers.size}")
                        InfoRow("TCP Sockets", "${transport.tcpConnectedPeers.size}")
                        InfoRow("BLE Radar", transport.bleStatusMessage)
                        InfoRow("Internet Backhaul", if (isOnline) "Reachable (AWS Ready)" else "Offline")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onOpenNearby,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                    ) { Text("Nearby") }
                    OutlinedButton(onClick = onOpenConnection, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, CardBorder)) {
                        Text("TCP Link", color = TealPrimary)
                    }
                    OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, CardBorder)) {
                        Text("Diagnostics", color = TealPrimary)
                    }
                }
            }

            item { SectionTitle("Recent Relay & Network Events") }

            if (events.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No Transport Events Logged",
                        subtitle = "Send, receive, or relay an SOS/ACK to see live packet events."
                    )
                }
            } else {
                items(events.take(25), key = { it.rowId }) { ev ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.direction, style = MaterialTheme.typography.labelMedium, color = TealPrimary)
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
