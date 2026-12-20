package com.resqnet.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.DeviceHeartbeatEntity
import com.resqnet.app.data.local.EmergencyCardEntity
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.repository.ExtendedOfflineCoordinator
import com.resqnet.app.data.repository.MeshTransportBridge
import com.resqnet.app.data.repository.ResQNetRepository
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.NotificationLifecycleState
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.security.OfflineSecurityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

private class TestMeshBridge : MeshTransportBridge {
    override val transportState: StateFlow<MeshTransportState> = MutableStateFlow(MeshTransportState())
    val sentFrames = mutableListOf<ProtocolMessage>()

    override fun discoverPeers() {}
    override fun refreshPeers() {}
    override fun stopDiscovery() {}
    override fun connectToPeer(address: String, preferGroupOwner: Boolean) {}
    override fun disconnectP2p() {}
    override fun refreshConnectionInfo() {}
    override fun broadcast(message: ProtocolMessage, excludeSocketId: String?, isForward: Boolean): Int {
        sentFrames += message
        return 1
    }
    override fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean {
        sentFrames += message
        return true
    }
}

@RunWith(RobolectricTestRunner::class)
class ExtendedPlatformAndMigrationTest {
    private lateinit var context: Context
    private lateinit var db: ResQNetDatabase
    private lateinit var prefs: AppPreferences
    private lateinit var bridge: TestMeshBridge
    private lateinit var repo: ResQNetRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ResQNetDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferences(context)
        bridge = TestMeshBridge()
        repo = ResQNetRepository(
            appContext = context,
            sosDao = db.sosDao(),
            preferences = prefs,
            cloudApiClient = CloudApiClient(),
            enqueueSyncFn = {},
            extendedDao = db.extendedDao()
        )
        repo.setTransportBridge(bridge)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun encryptionAndIntegrityVerifyCleanly() {
        val seed = "dm:dev-a:dev-b"
        val secretText = "Water rising near bridge gate, 2 injured"
        val enc = OfflineSecurityManager.encryptText(secretText, seed)
        val dec = OfflineSecurityManager.decryptText(enc, seed)
        assertEquals(secretText, dec)

        val sig = OfflineSecurityManager.signFrame("frame-1|$enc", seed)
        assertTrue(OfflineSecurityManager.verifyFrame("frame-1|$enc", sig, seed))
    }

    @Test
    fun encryptedOneToOneAndGroupMessagingPlusMediaChunkingWork() = runBlocking {
        val sent = repo.sendDirectMessage(
            recipientDeviceId = "dev-responder",
            text = "Trapped on 3rd floor",
            location = GeoLocation(24.86, 67.00, 8.0f)
        )
        assertNotNull(sent)
        assertTrue(sent!!.encrypted)
        val wire = bridge.sentFrames.first { it.type == MessageType.CHAT_DIRECT.name }
        assertNotNull(wire.encryptedPayload)

        // Simulate receiving group voice/file chunk transfer on peer
        val tempAudio = File(context.filesDir, "sample_voice.m4a").apply {
            writeBytes(ByteArray(40_000) { (it % 127).toByte() })
        }
        val (headerEntity, frames) = repo.mediaManager.buildMediaTransferFrames(
            parentMessageId = "grp-msg-1",
            file = tempAudio,
            mediaKind = "VOICE_NOTE",
            mimeType = "audio/mp4",
            durationSec = 4,
            originDeviceId = "dev-sender",
            displayName = "Sender"
        )
        assertEquals(2, frames.count { it.type == MessageType.MEDIA_CHUNK.name })
        // Deliver frames to coordinator (simulating peer side)
        val remoteCoordinator = ExtendedOfflineCoordinator(context, db.sosDao(), db.extendedDao(), repo.mediaManager)
        for (f in frames) {
            remoteCoordinator.handleExtendedInbound(f, "dev-receiver", "Receiver", "sock-1", false, bridge)
        }
        // Note same DB already had sender's mediaId so let's also verify a fresh mediaId assembly
        val freshMediaId = "media-rx-test"
        val rxHeader = ProtocolMessage(
            id = "mh-$freshMediaId",
            type = MessageType.MEDIA_HEADER.name,
            origin = "dev-sender",
            ref = "msg-rx-1",
            mediaId = freshMediaId,
            mediaKind = "VOICE_NOTE",
            mimeType = "audio/mp4",
            sha256 = headerEntity.sha256,
            totalBytes = headerEntity.totalBytes,
            totalChunks = headerEntity.totalChunks,
            durationSec = 4
        )
        remoteCoordinator.handleExtendedInbound(rxHeader, "dev-receiver", "Receiver", "sock-1", false, bridge)
        frames.filter { it.type == MessageType.MEDIA_CHUNK.name }.forEach { chunk ->
            remoteCoordinator.handleExtendedInbound(
                chunk.copy(id = "rx-${chunk.chunkIndex}", mediaId = freshMediaId),
                "dev-receiver", "Receiver", "sock-1", false, bridge
            )
        }
        val storedTransfer = db.extendedDao().getMediaTransfer(freshMediaId)!!
        assertEquals("VERIFIED", storedTransfer.status)
        assertTrue(File(storedTransfer.localPath).exists())
        tempAudio.delete()
        File(storedTransfer.localPath).delete()
        Unit
    }

    @Test
    fun disasterModeDetectsMissingDeviceAndSilencesReadNotifications() = runBlocking {
        prefs.setDisasterMode(true)
        db.extendedDao().upsertHeartbeat(
            DeviceHeartbeatEntity(
                deviceId = "dev-lost-phone",
                displayName = "Lost Citizen Phone",
                senderTag = "RN-LOST",
                lastLat = 24.8612,
                lastLng = 67.0099,
                accuracyMeters = 10f,
                batteryPercent = 14,
                disasterModeActive = true,
                reachabilityStatus = "ONLINE",
                lastSeenMs = System.currentTimeMillis() - 180_000L,
                lastCommsMs = System.currentTimeMillis() - 180_000L
            )
        )
        val missing = repo.checkMissingDevices()
        assertEquals(1, missing.size)
        assertEquals("MISSING_ALERT", missing.first().reachabilityStatus)
        assertTrue(bridge.sentFrames.any { it.type == MessageType.MISSING_ALERT.name })

        repo.onInboundProtocolMessage(
            ProtocolMessage(
                id = "sos-silence-test",
                type = MessageType.SOS.name,
                origin = "dev-other",
                name = "Other Citizen",
                ts = System.currentTimeMillis(),
                ttl = 4,
                prio = 4,
                cat = "FIRE",
                people = 1,
                injured = 0,
                text = "Kitchen fire on 1st floor"
            ),
            fromSocketId = "sock-9",
            fromIp = "192.168.49.9"
        )
        repo.markSosReadAndSilence("sos-silence-test")
        val updatedSos = db.sosDao().getById("sos-silence-test")!!
        assertEquals(NotificationLifecycleState.READ, updatedSos.notificationState)
        assertTrue(updatedSos.alertSilenced)
        Unit
    }

    @Test
    fun emergencyCardAndSafeCheckInPersistLocally() = runBlocking {
        repo.saveEmergencyCard(
            EmergencyCardEntity(
                deviceId = prefs.settings.value.deviceId,
                bloodGroup = "O+",
                medicalConditions = "Asthma",
                emergencyContact = "+91-9999900000",
                preferredLanguage = "hi",
                shareConsent = true
            )
        )
        val card = repo.observeEmergencyCard()!!.first()!!
        assertEquals("O+", card.bloodGroup)
        assertTrue(card.shareConsent)

        repo.sendSafeCheckIn("Reached elevated shelter", GeoLocation(24.87, 67.02, 5f))
        val checkins = repo.observeSafeCheckIns()!!.first()
        assertEquals(1, checkins.size)
        assertEquals("Reached elevated shelter", checkins.first().textBody)
        Unit
    }

    @Test
    fun nonDestructiveMigration4To5PreservesV4Rows() {
        val dbFile = context.getDatabasePath("migration_v4_test.db")
        if (dbFile.exists()) dbFile.delete()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE sos_reports (
                id TEXT NOT NULL PRIMARY KEY, protocolVersion INTEGER NOT NULL, messageType TEXT NOT NULL,
                originDeviceId TEXT NOT NULL, senderName TEXT, createdAtMs INTEGER NOT NULL, ttl INTEGER NOT NULL,
                priority INTEGER NOT NULL, category TEXT NOT NULL, peopleCount INTEGER NOT NULL, injuredCount INTEGER NOT NULL,
                description TEXT NOT NULL, latitude REAL, longitude REAL, locationAccuracy REAL, isMine INTEGER NOT NULL,
                localStatus TEXT NOT NULL, ackStatus TEXT NOT NULL, ackMessageId TEXT, ackBy TEXT, ackNote TEXT, ackAtMs INTEGER,
                cloudStatus TEXT NOT NULL, cloudError TEXT, cloudRetryCount INTEGER NOT NULL, lastCloudAttemptMs INTEGER,
                syncedAtMs INTEGER, hopCount INTEGER NOT NULL, forwardedFrom TEXT, forwardedToCount INTEGER NOT NULL,
                deliveredAtMs INTEGER, expiresAtMs INTEGER NOT NULL, relayPathCsv TEXT NOT NULL, reachedDevicesCsv TEXT NOT NULL,
                forwardedThroughRelay INTEGER NOT NULL, localAttachmentUri TEXT, s3AttachmentKey TEXT,
                beaconBroadcasted INTEGER NOT NULL, detectedViaBle INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE peer_events (
                rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, messageId TEXT NOT NULL,
                direction TEXT NOT NULL, peerAddressOrName TEXT NOT NULL, summary TEXT NOT NULL, timestampMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO sos_reports (
                id, protocolVersion, messageType, originDeviceId, createdAtMs, ttl, priority, category,
                peopleCount, injuredCount, description, isMine, localStatus, ackStatus, cloudStatus,
                cloudRetryCount, hopCount, forwardedToCount, expiresAtMs, relayPathCsv, reachedDevicesCsv,
                forwardedThroughRelay, beaconBroadcasted, detectedViaBle
            ) VALUES (
                'legacy-v4-id', 1, 'SOS', 'dev-v4', 1765301400000, 4, 5, 'TRAPPED',
                2, 1, 'Old v4 row preserved', 1, 'QUEUED', 'NONE', 'PENDING',
                0, 0, 0, 1765387800000, 'DeviceA', '', 0, 1, 0
            )
            """.trimIndent()
        )
        sqlite.version = 4
        sqlite.close()

        val migratedDb = Room.databaseBuilder(context, ResQNetDatabase::class.java, "migration_v4_test.db")
            .addMigrations(
                ResQNetDatabase.MIGRATION_1_2,
                ResQNetDatabase.MIGRATION_2_3,
                ResQNetDatabase.MIGRATION_3_4,
                ResQNetDatabase.MIGRATION_4_5
            )
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val row = migratedDb.sosDao().getById("legacy-v4-id")!!
            assertEquals("Old v4 row preserved", row.description)
            assertEquals(NotificationLifecycleState.RECEIVED, row.notificationState)
        }
        migratedDb.close()
        dbFile.delete()
    }

    @Test
    fun appPreferencesPersistOnboardingPhotoPresenceAndLastKnownLocation() {
        prefs.completeOnboarding(displayName = "Zain Rescue")
        prefs.setProfilePhotoPath("/storage/emulated/0/ResQNet/avatar.jpg")
        prefs.recordPresenceRefresh(1_765_500_000_000L)
        prefs.recordLastKnownLocation(lat = 24.8607, lng = 67.0011, accuracy = 7.5f, atMs = 1_765_500_001_000L)

        val reloaded = AppPreferences(context).settings.value
        assertTrue(reloaded.onboardingCompleted)
        assertEquals("Zain Rescue", reloaded.displayName)
        assertEquals("/storage/emulated/0/ResQNet/avatar.jpg", reloaded.profilePhotoPath)
        assertEquals(1_765_500_000_000L, reloaded.lastPresenceRefreshMs)
        assertEquals(24.8607, reloaded.lastKnownLat!!, 0.0005)
        assertEquals(67.0011, reloaded.lastKnownLng!!, 0.0005)
        assertEquals(7.5f, reloaded.lastKnownAccuracy!!, 0.01f)
        assertEquals(1_765_500_001_000L, reloaded.lastKnownLocAtMs)
    }

    @Test
    fun guestModePersistsRememberSessionAndExpiredJwtFallsBackWithoutDataLoss() {
        prefs.completeOnboarding(displayName = "Guest Citizen", asGuest = true)
        val guest = AppPreferences(context).settings.value
        assertTrue(guest.onboardingCompleted)
        assertTrue(guest.isGuestMode)
        assertEquals("GUEST", guest.authMode)
        assertEquals("Guest Citizen", guest.displayName)

        // Ephemeral login (rememberSession = false) must not persist token across restarts
        prefs.saveCognitoSession("zain@example.com", "eyJhbGciOiJub25lIn0.eyJleHAiOjQxMDI0NDQ4MDB9.sig", rememberSession = false)
        assertTrue(prefs.settings.value.isSignedIn)
        assertEquals("COGNITO", prefs.settings.value.authMode)
        val restartedAfterEphemeral = AppPreferences(context).settings.value
        assertTrue(!restartedAfterEphemeral.isSignedIn)
        assertEquals("Guest Citizen", restartedAfterEphemeral.displayName)

        // Expired JWT saved with rememberSession = true auto-clears to Guest Mode preserving profile
        val expiredJwt = "eyJhbGciOiJub25lIn0.eyJleHAiOjE1MDAwMDAwMDB9.sig"
        prefs.saveCognitoSession("zain@example.com", expiredJwt, rememberSession = true)
        val afterExpiry = AppPreferences(context).settings.value
        assertTrue(!afterExpiry.isSignedIn)
        assertTrue(afterExpiry.isGuestMode)
        assertEquals("Guest Citizen", afterExpiry.displayName)
    }
}
