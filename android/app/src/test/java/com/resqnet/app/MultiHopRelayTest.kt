package com.resqnet.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.TcpTransportEngine
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.ServerSocket

private class NodeHarness(
    val label: String,
    val deviceId: String,
    port: Int
) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val db: ResQNetDatabase = Room.inMemoryDatabaseBuilder(context, ResQNetDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    // Use isolated SharedPreferences file per virtual device node
    private val isolatedPrefsContext = object : android.content.ContextWrapper(context) {
        override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences {
            return context.getSharedPreferences("${name}_$deviceId", mode)
        }
    }
    val prefs = AppPreferences(isolatedPrefsContext)
    val repo: ResQNetRepository
    val tcp: TcpTransportEngine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        prefs.updateProfileAndMesh(
            displayName = label,
            autoForward = true,
            ttl = 4,
            autoCloudSync = false,
            bleEnabled = false,
            notificationsEnabled = false
        )
        repo = ResQNetRepository(
            appContext = context,
            sosDao = db.sosDao(),
            preferences = prefs,
            cloudApiClient = CloudApiClient(),
            enqueueSyncFn = {}
        )
        tcp = TcpTransportEngine(
            port = port,
            deviceIdProvider = { deviceId },
            displayNameProvider = { label },
            knownIdsProvider = { repo.getRecentKnownIds() },
            onHandshakeSyncNeeded = { socketId, missingIds ->
                repo.getMessagesForSync(missingIds).forEach { msg ->
                    tcp.sendToSocket(socketId, msg)
                }
            },
            onRetryPendingNeeded = { repo.retryPendingOutboundOverTcp() }
        )
        repo.setTransportBridge(object : MeshTransportBridge {
            override val transportState: StateFlow<MeshTransportState> = MutableStateFlow(MeshTransportState())
            override fun discoverPeers() {}
            override fun refreshPeers() {}
            override fun stopDiscovery() {}
            override fun connectToPeer(address: String, preferGroupOwner: Boolean) {}
            override fun disconnectP2p() {}
            override fun refreshConnectionInfo() {}
            override fun broadcast(message: ProtocolMessage, excludeSocketId: String?, isForward: Boolean): Int =
                tcp.broadcast(message, excludeSocketId, isForward)
            override fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean =
                tcp.sendToSocket(socketId, message)
        })
        scope.launch {
            tcp.inboundPackets.collect { pkt ->
                repo.onInboundProtocolMessage(pkt.message, pkt.fromSocketId, pkt.fromIp)
            }
        }
    }

    fun close() {
        tcp.shutdown()
        scope.cancel()
        db.close()
    }
}

@RunWith(RobolectricTestRunner::class)
class MultiHopRelayTest {

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun `real three-device A to B to C relay forwards SOS, propagates HAVE receipt, and returns ACK`() = runBlocking {
        val port = findFreePort()
        val nodeA = NodeHarness("Phone A", "dev-a", port)
        val nodeB = NodeHarness("Phone B", "dev-b", port)
        val nodeC = NodeHarness("Phone C", "dev-c", port)

        try {
            // B acts as Wi-Fi Direct Group Owner hub; A and C connect over real TCP sockets
            nodeB.tcp.startGroupOwnerServer()
            delay(150)
            nodeA.tcp.connectToGroupOwner("127.0.0.1")
            nodeC.tcp.connectToGroupOwner("127.0.0.1")

            withTimeout(6000) {
                nodeB.tcp.status.first { it.connectedPeers.size == 2 }
                nodeA.tcp.status.first { it.connectedPeers.isNotEmpty() }
                nodeC.tcp.status.first { it.connectedPeers.isNotEmpty() }
            }

            // 1. Phone A sends SOS
            val created = nodeA.repo.createAndSendSos(
                category = EmergencyCategory.TRAPPED,
                description = "Building stairwell blocked on floor 3",
                peopleCount = 4,
                injuredCount = 1,
                location = null,
                priorityOverride = 5
            )

            // 2. Phone B and Phone C both receive it with A -> B -> C relay path
            withTimeout(6000) {
                nodeB.repo.observeById(created.id).first { it != null }
                nodeC.repo.observeById(created.id).first { it != null }
            }

            val onC = nodeC.db.sosDao().getById(created.id)!!
            assertEquals(listOf("Phone A", "Phone B", "Phone C"), onC.relayPathList())
            assertTrue(onC.forwardedThroughRelay)
            assertEquals(2, onC.hopCount)
            assertEquals(2, onC.ttl) // A=4 -> B relays 3 -> C stores remaining 2

            // 3. Phone A should observe DELIVERED_TO_PEER and Phone C in reachedDevices via B's HAVE relay!
            withTimeout(6000) {
                nodeA.repo.observeById(created.id).first {
                    it != null &&
                        it.localStatus.rank >= LocalDeliveryStatus.DELIVERED_TO_PEER.rank &&
                        it.reachedDevicesList().contains("Phone C")
                }
            }

            // 4. Phone C acknowledges & resolves; ACK relays C -> B -> A!
            assertTrue(nodeC.repo.sendAcknowledgement(created.id, AckStatus.RESOLVED, "Rescued by team C"))
            withTimeout(6000) {
                nodeA.repo.observeById(created.id).first {
                    it?.localStatus == LocalDeliveryStatus.RESOLVED && it.ackStatus == AckStatus.RESOLVED
                }
            }
            val finalOnA = nodeA.db.sosDao().getById(created.id)!!
            assertEquals("Phone C", finalOnA.ackBy)
            assertEquals("Rescued by team C", finalOnA.ackNote)
        } finally {
            nodeA.close()
            nodeB.close()
            nodeC.close()
        }
    }

    @Test
    fun `sequential store-and-forward bridges disconnected A to B then B to C when C connects later`() = runBlocking {
        val port = findFreePort()
        val nodeA = NodeHarness("Phone A", "dev-seq-a", port)
        val nodeB = NodeHarness("Phone B", "dev-seq-b", port)
        val nodeC = NodeHarness("Phone C", "dev-seq-c", port)

        try {
            // Phase 1: Only A <-> B are connected; C is offline
            nodeB.tcp.startGroupOwnerServer()
            delay(150)
            nodeA.tcp.connectToGroupOwner("127.0.0.1")
            withTimeout(5000) {
                nodeB.tcp.status.first { it.connectedPeers.size == 1 }
            }

            val sos = nodeA.repo.createAndSendSos(
                category = EmergencyCategory.MEDICAL,
                description = "Need insulin offline",
                peopleCount = 1,
                injuredCount = 0,
                location = null
            )
            withTimeout(5000) {
                nodeB.repo.observeById(sos.id).first { it != null }
            }

            // Phase 2: A disconnects; C later connects to B -> HAVE handshake pushes retained SOS from B to C
            nodeA.tcp.stopAllConnections()
            withTimeout(4000) {
                nodeB.tcp.status.first { it.connectedPeers.isEmpty() }
            }

            nodeC.tcp.connectToGroupOwner("127.0.0.1")
            withTimeout(6000) {
                nodeC.repo.observeById(sos.id).first { it != null }
            }
            val onC = nodeC.db.sosDao().getById(sos.id)!!
            assertEquals(listOf("Phone A", "Phone B", "Phone C"), onC.relayPathList())
        } finally {
            nodeA.close()
            nodeB.close()
            nodeC.close()
        }
    }
}
