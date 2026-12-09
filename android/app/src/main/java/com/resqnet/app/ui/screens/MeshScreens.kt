package com.resqnet.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.network.DiscoveredPeer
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
    onDiscoverPeers: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectPeer: (String) -> Unit,
    onOpenConnectionDetails: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var missingPerms by remember { mutableStateOf(WifiDirectManager.missingPermissions(context)) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        missingPerms = WifiDirectManager.missingPermissions(context)
        if (missingPerms.isEmpty()) {
            onDiscoverPeers()
        }
    }

    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Nearby Devices",
                subtitle = "Wi-Fi Direct (No Router / No Internet)",
                onBack = onBack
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
            if (missingPerms.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = NavySurface),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = WarningAmber)
                                Spacer(Modifier.width(8.dp))
                                Text("Permissions Required", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                "Android requires Nearby Wi-Fi Devices and Location permission (plus System Location ON) to discover peers offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = { permLauncher.launch(missingPerms.toTypedArray()) }
                            ) {
                                Text("Grant Wi-Fi Direct Permissions")
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            missingPerms = WifiDirectManager.missingPermissions(context)
                            if (missingPerms.isNotEmpty()) {
                                permLauncher.launch(missingPerms.toTypedArray())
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
                            containerColor = if (transport.isDiscovering) WarningAmber else ResponderSky
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (transport.isDiscovering) "Stop Scan" else "Discover Peers")
                    }

                    OutlinedButton(
                        onClick = onOpenConnectionDetails,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        border = BorderStroke(1.dp, NavyBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("P2P Session")
                    }
                }
            }

            if (transport.lastError != null) {
                item {
                    StatusPill(text = transport.lastError, color = SosRed)
                }
            }

            item {
                SectionTitle("Discovered Peers (${transport.discoveredPeers.size})")
            }

            if (transport.discoveredPeers.isEmpty()) {
                item {
                    EmptyPlaceholder(
                        title = "No Nearby Devices Listed",
                        subtitle = "Make sure the other phone also opened ResQNet -> Nearby Devices and tapped Discover Peers with Wi-Fi and Location ON."
                    )
                }
            } else {
                items(transport.discoveredPeers, key = { it.deviceAddress }) { peer ->
                    PeerCard(peer = peer, onConnect = { onConnectPeer(peer.deviceAddress) })
                }
            }
        }
    }
}

@Composable
private fun PeerCard(peer: DiscoveredPeer, onConnect: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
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
                    color = if (peer.statusLabel == "Connected") ConnectedGreen else ResponderSky
                )
            }
            Spacer(Modifier.width(8.dp))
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

@Composable
fun WifiDirectConnectionScreen(
    transport: MeshTransportState,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenNearby: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Wi-Fi Direct & TCP Link",
                subtitle = "Port 8888 NDJSON Channel",
                onBack = onBack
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
                    InfoRow("Wi-Fi Direct Enabled", if (transport.isWifiP2pEnabled) "YES" else "NO")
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
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = NavyBackground,
        topBar = {
            ResQNetTopBar(
                title = "Network & Radio Status",
                subtitle = "Offline P2P + Internet Telemetry",
                onBack = onBack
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
                    StatTile(
                        label = "Packets Sent",
                        value = transport.packetsSent.toString(),
                        accent = ResponderSky,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Received",
                        value = transport.packetsReceived.toString(),
                        accent = ConnectedGreen,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Forwarded",
                        value = transport.packetsForwarded.toString(),
                        accent = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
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
                        InfoRow("Wi-Fi Direct", if (transport.isWifiP2pEnabled) "Ready" else "Disabled")
                        InfoRow("P2P Peers Found", "${transport.discoveredPeers.size}")
                        InfoRow("TCP Sockets", "${transport.tcpConnectedPeers.size}")
                        InfoRow("Internet Backhaul", if (isOnline) "Online (Cloud Ready)" else "Offline")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onOpenNearby, modifier = Modifier.weight(1f)) { Text("Discover Peers") }
                    OutlinedButton(
                        onClick = onOpenConnection,
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, NavyBorder)
                    ) { Text("TCP Session") }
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
