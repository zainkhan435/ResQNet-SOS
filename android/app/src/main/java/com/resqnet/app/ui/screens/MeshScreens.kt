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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.PeerEventEntity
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
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.NavyBackground
import com.resqnet.app.ui.theme.NavyBorder
import com.resqnet.app.ui.theme.NavySurface
import com.resqnet.app.ui.theme.ResponderSky
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun NearbyDevicesScreen(
    transport: MeshTransportState,
    onRefreshEnvironment: () -> Unit,
    onDiscoverPeers: () -> Unit,
    onRefreshPeers: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onDisconnectP2p: () -> Unit,
    onOpenConnectionDetails: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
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
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Nearby Devices",
                subtitle = "Wi-Fi Direct (No Router / No Internet)",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = ResponderSky)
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
            // 1. Hardware & Permission Prerequisites Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavySurface),
                    border = BorderStroke(
                        1.dp,
                        if (transport.isWifiAdapterEnabled && transport.hasP2pPermissions) NavyBorder else WarningAmber.copy(alpha = 0.6f)
                    ),
                    shape = RoundedCornerShape(14.dp)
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
                                Text("Wi-Fi Radio", style = MaterialTheme.typography.titleMedium)
                            }
                            StatusPill(
                                text = if (transport.isWifiAdapterEnabled) "ON" else "OFF",
                                color = if (transport.isWifiAdapterEnabled) ConnectedGreen else SosRed
                            )
                        }

                        if (!transport.isWifiAdapterEnabled) {
                            Text(
                                text = "Wi-Fi must be switched ON for Wi-Fi Direct. Android does not allow apps to toggle Wi-Fi silently.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { openWifiSettingsPanel(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = NavyBackground)
                            ) {
                                Text("Open Android Wi-Fi Panel")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = ResponderSky)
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
                                    val toRequest = WifiDirectManager.missingRecommendedPermissions(context)
                                    permLauncher.launch(toRequest.toTypedArray())
                                }
                            ) {
                                Text("Grant Nearby Wi-Fi Permissions")
                            }
                        }

                        if (!transport.isLocationServiceEnabled && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Location Services Required (Android < 13)", color = WarningAmber, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { openLocationSettings(context) }) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Enable")
                                }
                            }
                        } else if (!transport.isLocationServiceEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "System Location is OFF (some devices need Location ON for P2P)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { openLocationSettings(context) }) {
                                    Text("Location")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Discovery / Refresh / Disconnect Controls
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
                            containerColor = if (transport.isDiscovering) WarningAmber else ResponderSky,
                            contentColor = NavyBackground
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (transport.discoveryStatus == DiscoveryStatus.SCANNING) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp), color = NavyBackground)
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
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh")
                    }
                }
            }

            // 3. Current Group / TCP Connection Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavySurface),
                    border = BorderStroke(1.dp, if (transport.isTcpReady) ConnectedGreen else NavyBorder),
                    shape = RoundedCornerShape(14.dp)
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
                                    else -> "Not Connected to a Peer"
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
                                border = BorderStroke(1.dp, NavyBorder)
                            ) {
                                Text("Session")
                            }
                        }
                    }
                }
            }

            // 4. Error Banner with Retry Action
            if (!transport.lastError.isNullOrBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SosRed.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, SosRed.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SosRed)
                                Spacer(Modifier.width(8.dp))
                                Text("Wi-Fi Direct Error", style = MaterialTheme.typography.titleMedium, color = SosRed)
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
                                    border = BorderStroke(1.dp, NavyBorder)
                                ) {
                                    Text("Location Settings")
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle("Discovered Peers (${transport.discoveredPeers.size})")
            }

            if (transport.discoveredPeers.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = if (transport.isDiscovering) "Scanning for Nearby Phones..." else "No Nearby Devices Found",
                        subtitle = "Ensure BOTH phones have Wi-Fi ON, opened ResQNet -> Nearby Devices, and tapped Discover Peers."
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
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, if (isConnected) ConnectedGreen else NavyBorder),
        shape = RoundedCornerShape(14.dp)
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
                    color = if (isConnected) ConnectedGreen else ResponderSky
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
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Wi-Fi Direct & TCP Link",
                subtitle = "Port 8888 NDJSON Channel",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = ResponderSky)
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
                colors = CardDefaults.cardColors(containerColor = NavySurface),
                border = BorderStroke(1.dp, if (transport.isTcpReady) ConnectedGreen else NavyBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Session Topology", style = MaterialTheme.typography.titleLarge)
                    InfoRow("Wi-Fi Adapter", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                    InfoRow("Wi-Fi Direct Ready", if (transport.isWifiP2pEnabled) "YES" else "NO")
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
                    subtitle = "Pair via Nearby Devices first. Group Client automatically connects to Group Owner port 8888."
                )
                OutlinedButton(
                    onClick = onOpenNearby,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, NavyBorder)
                ) {
                    Text("Go to Nearby Devices")
                }
            } else {
                transport.tcpConnectedPeers.forEach { tcpPeer ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = NavySurface),
                        border = BorderStroke(1.dp, ConnectedGreen.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(12.dp)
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
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Network & Radio Status",
                subtitle = "Offline P2P + Internet Telemetry",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenDiagnostics) {
                        Icon(Icons.Default.BugReport, contentDescription = "Diagnostics", tint = ResponderSky)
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
                    StatTile("Packets Sent", transport.packetsSent.toString(), ResponderSky, Modifier.weight(1f))
                    StatTile("Received", transport.packetsReceived.toString(), ConnectedGreen, Modifier.weight(1f))
                    StatTile("Forwarded", transport.packetsForwarded.toString(), WarningAmber, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = NavySurface),
                    border = BorderStroke(1.dp, NavyBorder),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        InfoRow("This Device", transport.thisDeviceName.ifBlank { "Android Device" })
                        InfoRow("Wi-Fi Adapter", if (transport.isWifiAdapterEnabled) "ON" else "OFF")
                        InfoRow("P2P Peers Found", "${transport.discoveredPeers.size}")
                        InfoRow("TCP Sockets", "${transport.tcpConnectedPeers.size}")
                        InfoRow("Internet Backhaul", if (isOnline) "Reachable (AWS Ready)" else "Offline")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onOpenNearby, modifier = Modifier.weight(1f)) { Text("Nearby") }
                    OutlinedButton(onClick = onOpenConnection, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, NavyBorder)) {
                        Text("TCP Link")
                    }
                    OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.weight(1f), border = BorderStroke(1.dp, NavyBorder)) {
                        Text("Diagnostics")
                    }
                }
            }

            item { SectionTitle("Recent Transport Events") }

            if (events.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No Transport Events Logged",
                        subtitle = "Send or receive an SOS, ACK, or sync event to observe live traffic."
                    )
                }
            } else {
                items(events.take(25), key = { it.rowId }) { ev ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavySurface),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.direction, style = MaterialTheme.typography.labelMedium, color = ResponderSky)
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
