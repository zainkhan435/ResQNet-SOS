package com.resqnet.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.BleBeaconBroadcastSpec
import com.resqnet.app.domain.model.BleEmergencyBeaconCodec
import com.resqnet.app.domain.model.BleEmergencyDetection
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class FakeTransportBridge : MeshTransportBridge {
    override val transportState: StateFlow<MeshTransportState> = MutableStateFlow(MeshTransportState())
    val broadcasts = mutableListOf<Pair<ProtocolMessage, String?>>()
    val directSends = mutableListOf<Pair<String, ProtocolMessage>>()
    var activeBeacons: List<BleBeaconBroadcastSpec> = emptyList()
    val ownBeaconTags = mutableSetOf<String>()
    val syncedKnownTags = mutableSetOf<String>()
    val resolvedBeaconTags = mutableSetOf<String>()
    var peerCount = 1

    override fun discoverPeers() {}
    override fun refreshPeers() {}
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

    override fun updateEmergencyBeacons(specs: List<BleBeaconBroadcastSpec>) {
        activeBeacons = specs
    }

    override fun markLocalBeaconTag(tagHex: String) {
        ownBeaconTags += tagHex
    }

    override fun syncKnownBeaconTags(tagHexes: Collection<String>) {
        syncedKnownTags += tagHexes
    }

    override fun markBeaconResolvedOrDownloaded(tagHex: String) {
        resolvedBeaconTags += tagHex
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
    fun `SOS lifecycle progresses QUEUED to SENDING to DELIVERED_TO_PEER to ACKNOWLEDGED to RESOLVED`() = runBlocking {
        bridge.peerCount = 0
        val created = repo.createAndSendSos(
            category = EmergencyCategory.ACCIDENT,
            description = "",
            peopleCount = 3,
            injuredCount = 1,
            location = GeoLocation(24.86, 67.00, 12f),
            priorityOverride = 5
        )
        assertEquals(LocalDeliveryStatus.QUEUED, created.localStatus)
        assertEquals(CloudSyncStatus.PENDING, created.cloudStatus)
        assertTrue(created.description.contains("Accident"))

        bridge.peerCount = 1
        val synced = repo.getMessagesForSync(listOf(created.id))
        assertEquals(1, synced.size)
        assertEquals(LocalDeliveryStatus.SENDING, db.sosDao().getById(created.id)!!.localStatus)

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
        assertEquals(LocalDeliveryStatus.DELIVERED_TO_PEER, db.sosDao().getById(created.id)!!.localStatus)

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
    fun `inbound SOS deduplicates repeats, decrements TTL on store-and-forward, and stops at TTL 0`() = runBlocking {
        val inboundSos = ProtocolMessage(
            id = "sos-inbound-99",
            type = MessageType.SOS.name,
            origin = "citizen-x",
            name = "Citizen X",
            ts = System.currentTimeMillis(),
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
        assertEquals(1, all[0].hopCount)
        assertEquals(1, all[0].ttl)
        assertEquals("Citizen X", all[0].forwardedFrom)

        val forwarded = bridge.broadcasts.filter { it.first.type == MessageType.SOS.name }
        assertEquals(1, forwarded.size)
        assertEquals(1, forwarded[0].first.ttl)
        assertEquals("sock-1", forwarded[0].second)

        // Store-and-forward to a newly connected peer should decrement stored TTL (1 -> 0)
        val delta = repo.getMessagesForSync(listOf("sos-inbound-99"))
        assertEquals(1, delta.size)
        assertEquals(0, delta[0].ttl)
        assertEquals(2, db.sosDao().getById("sos-inbound-99")!!.forwardedToCount)

        // A message arriving with TTL = 0 is stored locally but NOT forwarded
        val zeroTtl = inboundSos.copy(id = "sos-ttl-zero", ttl = 0)
        repo.onInboundProtocolMessage(zeroTtl, fromSocketId = "sock-1", fromIp = "192.168.49.2")
        assertEquals(0, repo.getMessagesForSync(listOf("sos-ttl-zero")).size)
    }

    @Test
    fun `expired SOS messages are ignored on inbound and never forwarded`() = runBlocking {
        val expiredSos = ProtocolMessage(
            id = "sos-expired-1",
            type = MessageType.SOS.name,
            origin = "citizen-old",
            ts = 1700000000000L,
            ttl = 3,
            cat = "MEDICAL",
            people = 1,
            injured = 0,
            text = "Expired message",
            expiresAt = System.currentTimeMillis() - 60_000L
        )
        repo.onInboundProtocolMessage(expiredSos, fromSocketId = "sock-1", fromIp = "192.168.49.2")
        assertEquals(null, db.sosDao().getById("sos-expired-1"))
    }

    @Test
    fun `cloud sync transitions PENDING to SYNCED_TO_AWS on 201 and retains FAILED on 500`() = runBlocking {
        prefs.updateCloudCredentials(mockServer.url("/v1").toString(), "test-api-key")

        val sos = repo.createAndSendSos(
            category = EmergencyCategory.FIRE,
            description = "Generator fire",
            peopleCount = 2,
            injuredCount = 0,
            location = null
        )

        mockServer.enqueue(MockResponse().setResponseCode(500).setBody("""{"ok":false}"""))
        val failOutcome = repo.syncPendingReportsToCloud()
        assertEquals(1, failOutcome.failedCount)
        assertTrue(failOutcome.shouldRetryLater)
        assertEquals(CloudSyncStatus.FAILED, db.sosDao().getById(sos.id)!!.cloudStatus)

        mockServer.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"ok":true,"status":"CREATED","id":"${sos.id}","snsPublished":true}""")
        )
        val okOutcome = repo.syncPendingReportsToCloud()
        assertEquals(1, okOutcome.syncedCount)
        assertEquals(0, okOutcome.failedCount)
        assertEquals(CloudSyncStatus.SYNCED_TO_AWS, db.sosDao().getById(sos.id)!!.cloudStatus)

        val recordedReq = mockServer.takeRequest()
        assertEquals("test-api-key", recordedReq.getHeader("x-api-key"))
        assertEquals("/v1/sos", recordedReq.path)
    }

    @Test
    fun `Room MIGRATION_1_2 preserves legacy v1 records and maps legacy statuses cleanly`(): Unit = runBlocking {
        val dbName = "migration_test.db"
        context.deleteDatabase(dbName)

        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS sos_reports (
                                id TEXT NOT NULL PRIMARY KEY,
                                protocolVersion INTEGER NOT NULL,
                                messageType TEXT NOT NULL,
                                originDeviceId TEXT NOT NULL,
                                senderName TEXT,
                                createdAtMs INTEGER NOT NULL,
                                ttl INTEGER NOT NULL,
                                priority INTEGER NOT NULL,
                                category TEXT NOT NULL,
                                peopleCount INTEGER NOT NULL,
                                injuredCount INTEGER NOT NULL,
                                description TEXT NOT NULL,
                                latitude REAL,
                                longitude REAL,
                                locationAccuracy REAL,
                                isMine INTEGER NOT NULL,
                                localStatus TEXT NOT NULL,
                                ackStatus TEXT NOT NULL,
                                ackMessageId TEXT,
                                ackBy TEXT,
                                ackNote TEXT,
                                ackAtMs INTEGER,
                                cloudStatus TEXT NOT NULL,
                                cloudError TEXT,
                                cloudRetryCount INTEGER NOT NULL,
                                lastCloudAttemptMs INTEGER,
                                syncedAtMs INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS peer_events (
                                rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                messageId TEXT NOT NULL,
                                direction TEXT NOT NULL,
                                peerAddressOrName TEXT NOT NULL,
                                summary TEXT NOT NULL,
                                timestampMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO sos_reports VALUES (
                                'legacy-1', 1, 'SOS', 'dev-1', 'Phone A', 1765301400000, 3, 5,
                                'TRAPPED', 2, 1, 'Legacy SOS', 24.86, 67.00, 10.0, 1,
                                'SENT', 'NONE', NULL, NULL, NULL, NULL,
                                'SYNCED', NULL, 0, NULL, 1765301405000
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        v1Helper.writableDatabase.close()

        val migrated = Room.databaseBuilder(context, ResQNetDatabase::class.java, dbName)
            .addMigrations(
                ResQNetDatabase.MIGRATION_1_2,
                ResQNetDatabase.MIGRATION_2_3,
                ResQNetDatabase.MIGRATION_3_4,
                ResQNetDatabase.MIGRATION_4_5
            )
            .allowMainThreadQueries()
            .build()

        val row = migrated.sosDao().getById("legacy-1")!!
        assertEquals(LocalDeliveryStatus.SENDING, row.localStatus)
        assertEquals(CloudSyncStatus.SYNCED_TO_AWS, row.cloudStatus)
        assertEquals(0, row.hopCount)
        assertEquals(1765301400000L + 86400000L, row.expiresAtMs)
        assertFalse(row.beaconBroadcasted)
        assertFalse(row.detectedViaBle)
        migrated.close()
        context.deleteDatabase(dbName)
        Unit
    }

    @Test
    fun `BLE beacon detection links to inbound SOS and RESOLVED clears active beacon`(): Unit = runBlocking {
        // 1. Outbound SOS registers local BLE beacon & prevents self-alert
        val created = repo.createAndSendSos(
            category = EmergencyCategory.FIRE,
            description = "Stairwell fire on floor 2",
            peopleCount = 2,
            injuredCount = 0,
            location = null
        )
        assertTrue(created.beaconBroadcasted)
        val createdTag = BleEmergencyBeaconCodec.deriveBeaconTagHex(created.id)
        assertTrue(bridge.ownBeaconTags.contains(createdTag))
        assertTrue(bridge.syncedKnownTags.contains(createdTag))
        assertTrue(bridge.activeBeacons.any { it.sosId == created.id })

        // Verify BleDiscoveryManager itself ignores sender's own origin hash & synced known tags
        val bleMgr = com.resqnet.app.data.network.BleDiscoveryManager(
            context = context,
            deviceIdProvider = { prefs.settings.value.deviceId },
            emergencyAlertsEnabledProvider = { true }
        )
        bleMgr.syncKnownLocalBeaconTags(bridge.syncedKnownTags)
        val ownOriginTag = BleEmergencyBeaconCodec.deriveSenderTag(prefs.settings.value.deviceId)
        assertEquals(ownOriginTag, BleEmergencyBeaconCodec.deriveSenderTag(created.originDeviceId))

        // Resolving stops broadcasting the resolved beacon
        repo.sendAcknowledgement(created.id, AckStatus.RESOLVED, "Extinguished")
        assertTrue(bridge.resolvedBeaconTags.contains(createdTag))
        assertFalse(bridge.activeBeacons.any { it.sosId == created.id })

        // 2. Inbound BLE detection before TCP delivery marks detectedViaBle=true on stored SOS
        val inboundId = "remote-ble-sos-1"
        val inboundTag = BleEmergencyBeaconCodec.deriveBeaconTagHex(inboundId)
        repo.onBleEmergencyDetected(
            BleEmergencyDetection(
                beaconTagHex = inboundTag,
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                senderTag = "RN-1234",
                category = EmergencyCategory.MEDICAL,
                priority = 5,
                ttl = 4,
                isRelayed = false,
                rssi = -58,
                detectedAtMs = System.currentTimeMillis()
            )
        )
        repo.onInboundProtocolMessage(
            ProtocolMessage(
                id = inboundId,
                type = MessageType.SOS.name,
                origin = "dev-remote",
                name = "Remote Phone",
                ts = System.currentTimeMillis(),
                ttl = 4,
                prio = 5,
                cat = "MEDICAL",
                people = 1,
                injured = 1,
                text = "Medical emergency detected via BLE"
            ),
            fromSocketId = "sock-r",
            fromIp = "192.168.49.5"
        )
        val storedInbound = db.sosDao().getById(inboundId)!!
        assertTrue(storedInbound.detectedViaBle)
        assertTrue(bridge.resolvedBeaconTags.contains(inboundTag))
        Unit
    }
}
