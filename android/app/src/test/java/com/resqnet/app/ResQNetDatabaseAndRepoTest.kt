package com.resqnet.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FakeTransportBridge : MeshTransportBridge {
    override val transportState: StateFlow<MeshTransportState> = MutableStateFlow(MeshTransportState())
    val broadcasts = mutableListOf<Pair<ProtocolMessage, String?>>()
    val directSends = mutableListOf<Pair<String, ProtocolMessage>>()
    var peerCount = 1

    override fun discoverPeers() {}
    override fun stopDiscovery() {}
    override fun connectToPeer(address: String, preferGroupOwner: Boolean) {}
    override fun disconnectP2p() {}
    override fun refreshConnectionInfo() {}

    override fun broadcast(message: ProtocolMessage, excludeSocketId: String?, isForward: Boolean): Int {
        broadcasts += message to excludeSocketId
        return peerCount
    }

    override fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean {
        directSends += socketId to message
        return true
    }
}

@RunWith(RobolectricTestRunner::class)
class ResQNetDatabaseAndRepoTest {

    private lateinit var context: Context
    private lateinit var db: ResQNetDatabase
    private lateinit var prefs: AppPreferences
    private lateinit var bridge: FakeTransportBridge
    private lateinit var mockServer: MockWebServer
    private lateinit var repo: ResQNetRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ResQNetDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferences(context)
        bridge = FakeTransportBridge()
        mockServer = MockWebServer()
        mockServer.start()

        repo = ResQNetRepository(
            appContext = context,
            sosDao = db.sosDao(),
            preferences = prefs,
            cloudApiClient = CloudApiClient(),
            enqueueSyncFn = {}
        )
        repo.setTransportBridge(bridge)
    }

    @After
    fun teardown() {
        mockServer.shutdown()
        db.close()
    }

    @Test
    fun `SOS lifecycle progresses QUEUED to SENT to DELIVERED to ACKNOWLEDGED to RESOLVED`() = runBlocking {
        bridge.peerCount = 0
        val created = repo.createAndSendSos(
            category = EmergencyCategory.TRAPPED,
            description = "Flooded ground floor",
            peopleCount = 3,
            injuredCount = 1,
            location = GeoLocation(24.86, 67.00, 12f)
        )
        assertEquals(LocalDeliveryStatus.QUEUED, created.localStatus)
        assertEquals(CloudSyncStatus.PENDING, created.cloudStatus)

        bridge.peerCount = 1
        val synced = repo.getMessagesForSync(listOf(created.id))
        assertEquals(1, synced.size)
        assertEquals(LocalDeliveryStatus.SENT, db.sosDao().getById(created.id)!!.localStatus)

        repo.onInboundProtocolMessage(
            ProtocolMessage(
                id = "have-1",
                type = MessageType.HAVE.name,
                origin = "responder-b",
                ts = System.currentTimeMillis(),
                ttl = 0,
                haveIds = listOf(created.id)
            ),
            fromSocketId = "sock-b",
            fromIp = "192.168.49.1"
        )
        assertEquals(LocalDeliveryStatus.DELIVERED, db.sosDao().getById(created.id)!!.localStatus)

        repo.onInboundProtocolMessage(
            ProtocolMessage(
                id = "ack-1",
                type = MessageType.ACK.name,
                origin = "responder-b",
                name = "Responder Unit 1",
                ts = System.currentTimeMillis(),
                ttl = 2,
                ref = created.id,
                ackStatus = AckStatus.RESPONDER_ACK.name,
                text = "En route"
            ),
            fromSocketId = "sock-b",
            fromIp = "192.168.49.1"
        )
        assertEquals(LocalDeliveryStatus.ACKNOWLEDGED, db.sosDao().getById(created.id)!!.localStatus)

        repo.sendAcknowledgement(created.id, AckStatus.RESOLVED, "Evacuated safely")
        val finalEntity = db.sosDao().getById(created.id)!!
        assertEquals(LocalDeliveryStatus.RESOLVED, finalEntity.localStatus)
        assertEquals(AckStatus.RESOLVED, finalEntity.ackStatus)
        assertEquals(CloudSyncStatus.PENDING, finalEntity.cloudStatus)
    }

    @Test
    fun `inbound SOS deduplicates repeats and forwards once with decremented TTL excluding source`() = runBlocking {
        val inboundSos = ProtocolMessage(
            id = "sos-inbound-99",
            type = MessageType.SOS.name,
            origin = "citizen-x",
            name = "Citizen X",
            ts = 1765301400000L,
            ttl = 2,
            prio = 5,
            cat = "MEDICAL",
            people = 2,
            injured = 1,
            text = "Severe injury"
        )

        repo.onInboundProtocolMessage(inboundSos, fromSocketId = "sock-1", fromIp = "192.168.49.2")
        repo.onInboundProtocolMessage(inboundSos, fromSocketId = "sock-1", fromIp = "192.168.49.2")

        val all = db.sosDao().observeAllByNewest().first()
        assertEquals(1, all.size)
        // Forwarded exactly once with TTL=1 and excludeSocketId="sock-1"
        val forwarded = bridge.broadcasts.filter { it.first.type == MessageType.SOS.name }
        assertEquals(1, forwarded.size)
        assertEquals(1, forwarded[0].first.ttl)
        assertEquals("sock-1", forwarded[0].second)
    }

    @Test
    fun `cloud sync transitions PENDING to SYNCED on 201 and retains FAILED on 500`() = runBlocking {
        prefs.updateCloudCredentials(mockServer.url("/v1").toString(), "test-api-key")

        val sos = repo.createAndSendSos(
            category = EmergencyCategory.FIRE,
            description = "Generator fire",
            peopleCount = 2,
            injuredCount = 0,
            location = null
        )

        // First attempt fails with HTTP 500
        mockServer.enqueue(MockResponse().setResponseCode(500).setBody("""{"ok":false}"""))
        val failOutcome = repo.syncPendingReportsToCloud()
        assertEquals(1, failOutcome.failedCount)
        assertTrue(failOutcome.shouldRetryLater)
        assertEquals(CloudSyncStatus.FAILED, db.sosDao().getById(sos.id)!!.cloudStatus)

        // Second attempt succeeds with HTTP 201
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"ok":true,"status":"CREATED","id":"${sos.id}","snsPublished":true}""")
        )
        val okOutcome = repo.syncPendingReportsToCloud()
        assertEquals(1, okOutcome.syncedCount)
        assertEquals(0, okOutcome.failedCount)
        assertEquals(CloudSyncStatus.SYNCED, db.sosDao().getById(sos.id)!!.cloudStatus)

        val recordedReq = mockServer.takeRequest()
        assertEquals("test-api-key", recordedReq.getHeader("x-api-key"))
        assertEquals("/v1/sos", recordedReq.path)
    }
}
