package com.resqnet.app.data.repository

import android.content.Context
import android.net.Uri
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ChatMessageEntity
import com.resqnet.app.data.local.DeviceHeartbeatEntity
import com.resqnet.app.data.local.EmergencyCardEntity
import com.resqnet.app.data.local.EmergencyGroupEntity
import com.resqnet.app.data.local.ExtendedDao
import com.resqnet.app.data.local.LocationHistoryEntity
import com.resqnet.app.data.local.MediaTransferEntity
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.local.SosDao
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.media.MediaCaptureAndTransferManager
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.remote.CloudCallResult
import com.resqnet.app.data.remote.CloudSyncWorker
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.BleBeaconBroadcastSpec
import com.resqnet.app.domain.model.BleEmergencyBeaconCodec
import com.resqnet.app.domain.model.BleEmergencyDetection
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.NotificationLifecycleState
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.domain.model.SeverityCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SyncRunOutcome(
    val syncedCount: Int,
    val failedCount: Int,
    val shouldRetryLater: Boolean,
    val message: String
)

interface MeshTransportBridge {
    val transportState: StateFlow<MeshTransportState>
    fun discoverPeers()
    fun refreshPeers()
    fun stopDiscovery()
    fun connectToPeer(address: String, preferGroupOwner: Boolean = false)
    fun disconnectP2p()
    fun refreshConnectionInfo()
    fun broadcast(message: ProtocolMessage, excludeSocketId: String? = null, isForward: Boolean = false): Int
    fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean
    fun updateEmergencyBeacons(specs: List<BleBeaconBroadcastSpec>) {}
    fun markLocalBeaconTag(tagHex: String) {}
    fun syncKnownBeaconTags(tagHexes: Collection<String>) {}
    fun markBeaconResolvedOrDownloaded(tagHex: String) {}
    fun ensureBleMonitoringActive() {}
}

class ResQNetRepository(
    private val appContext: Context,
    private val sosDao: SosDao,
    private val preferences: AppPreferences,
    private val cloudApiClient: CloudApiClient,
    private val enqueueSyncFn: (Context) -> Unit = { CloudSyncWorker.enqueue(it) },
    private val extendedDao: ExtendedDao? = null,
    val mediaManager: MediaCaptureAndTransferManager = MediaCaptureAndTransferManager(appContext)
) {
    private val _transportState = MutableStateFlow(MeshTransportState())
    val transportState: StateFlow<MeshTransportState> = _transportState.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow("Waiting for pending reports")
    val lastSyncSummary: StateFlow<String> = _lastSyncSummary.asStateFlow()

    private val _incomingSosAlerts = MutableSharedFlow<SosEntity>(extraBufferCapacity = 16)
    val incomingSosAlerts: SharedFlow<SosEntity> = _incomingSosAlerts.asSharedFlow()

    private val _incomingNormalMessages = MutableSharedFlow<ChatMessageEntity>(extraBufferCapacity = 24)
    val incomingNormalMessages: SharedFlow<ChatMessageEntity> = _incomingNormalMessages.asSharedFlow()

    private val extendedCoordinator: ExtendedOfflineCoordinator? = extendedDao?.let {
        ExtendedOfflineCoordinator(appContext, sosDao, it, mediaManager) { chatEntity ->
            _incomingNormalMessages.emit(chatEntity)
        }
    }

    private val _missingDeviceAlerts = MutableSharedFlow<DeviceHeartbeatEntity>(extraBufferCapacity = 16)
    val missingDeviceAlerts: SharedFlow<DeviceHeartbeatEntity> = _missingDeviceAlerts.asSharedFlow()

    private val bleDetectedTags = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var activeBridge: MeshTransportBridge? = null

    fun observeAllByPriority(): Flow<List<SosEntity>> = sosDao.observeAllByPriority()
    fun observeAllByNewest(): Flow<List<SosEntity>> = sosDao.observeAllByNewest()
    fun observeById(id: String): Flow<SosEntity?> = sosDao.observeById(id)
    fun observeRecentEvents(limit: Int = 100): Flow<List<PeerEventEntity>> =
        sosDao.observeRecentEvents(limit)

    fun observeConversation(peerDeviceId: String): Flow<List<ChatMessageEntity>>? {
        val coord = extendedCoordinator ?: return null
        val dao = extendedDao ?: return null
        val convId = coord.buildConversationId(preferences.settings.value.deviceId, peerDeviceId)
        return dao.observeConversation(convId)
    }

    fun observeGroupMessages(groupId: String): Flow<List<ChatMessageEntity>>? =
        extendedDao?.observeGroupMessages(groupId)

    fun observeGroups(): Flow<List<EmergencyGroupEntity>>? = extendedDao?.observeGroups()
    fun observeSafeCheckIns(): Flow<List<ChatMessageEntity>>? = extendedDao?.observeSafeCheckIns()
    fun observeAllChatMessages(): Flow<List<ChatMessageEntity>>? = extendedDao?.observeAllMessages()
    fun observeAllMediaTransfers(): Flow<List<MediaTransferEntity>>? = extendedDao?.observeAllMediaTransfers()
    fun observeHeartbeats(): Flow<List<DeviceHeartbeatEntity>>? = extendedDao?.observeHeartbeats()
    fun observeEmergencyCard(): Flow<EmergencyCardEntity?>? =
        extendedDao?.observeEmergencyCard(preferences.settings.value.deviceId)
    fun observeLocationHistory(limit: Int = 50): Flow<List<LocationHistoryEntity>>? =
        extendedDao?.observeLocationHistory(limit)

    fun setTransportBridge(bridge: MeshTransportBridge?) {
        activeBridge = bridge
    }

    suspend fun attachService(service: MeshTransportBridge) {
        setTransportBridge(service)
        service.transportState.collect { state ->
            _transportState.value = state
        }
    }

    fun startPeerDiscovery() {
        ensureForegroundService()
        activeBridge?.discoverPeers()
    }

    fun refreshPeers() {
        ensureForegroundService()
        activeBridge?.refreshPeers()
    }

    fun stopPeerDiscovery() = activeBridge?.stopDiscovery()

    fun connectToPeer(address: String, preferGroupOwner: Boolean = false) {
        ensureForegroundService()
        activeBridge?.connectToPeer(address, preferGroupOwner)
    }

    fun disconnectPeer() = activeBridge?.disconnectP2p()
    fun refreshP2pConnection() = activeBridge?.refreshConnectionInfo()

    private fun ensureForegroundService() {
        if (activeBridge?.transportState?.value?.foregroundServiceRunning != true) {
            runCatching { ResQNetMeshService.start(appContext) }
        }
    }

    suspend fun getRecentKnownIds(): List<String> = sosDao.getRecentIds(150)

    /**
     * Multi-hop store-and-forward delta exchange when a peer connects and exchanges HAVE:
     * - Locally created non-expired SOS/ACK are always sent to peers missing them.
     * - Received non-expired SOS are forwarded if autoForward is enabled and TTL > 0,
     *   decrementing TTL, appending self to relayPath, and preventing loops.
     */
    suspend fun getMessagesForSync(missingIds: List<String>): List<ProtocolMessage> {
        val settings = preferences.settings.value
        val now = System.currentTimeMillis()
        val entities = sosDao.getByIds(missingIds.take(100))
        val out = mutableListOf<ProtocolMessage>()
        for (entity in entities) {
            if (entity.isExpired(now)) continue
            if (entity.isMine) {
                out += entity.toSosProtocolMessage()
                entity.toAckProtocolMessage()?.let { out += it }
                if (entity.localStatus == LocalDeliveryStatus.CREATED || entity.localStatus == LocalDeliveryStatus.QUEUED) {
                    sosDao.advanceLocalStatus(entity.id, LocalDeliveryStatus.SENDING)
                }
            } else if (settings.autoForwardEnabled && entity.ttl > 0) {
                val decremented = ProtocolCodec.decrementForForward(
                    msg = entity.toSosProtocolMessage(),
                    relayNodeLabel = settings.displayName,
                    nowMs = now
                )
                if (decremented != null) {
                    out += decremented
                    entity.toAckProtocolMessage()?.let { out += it }
                    sosDao.incrementForwardedToCount(entity.id, 1)
                    sosDao.insertEvent(
                        PeerEventEntity(
                            messageId = entity.id,
                            direction = "FORWARDED",
                            peerAddressOrName = "New P2P Peer",
                            summary = "Store-and-forward relay (ttl=${decremented.ttl}, path=${decremented.relayPath?.joinToString("->")})"
                        )
                    )
                }
            }
        }
        return out
    }

    suspend fun retryPendingOutboundOverTcp(): Int {
        val bridge = activeBridge ?: return 0
        val pending = sosDao.getPendingOutbound()
        var retried = 0
        for (entity in pending) {
            if (entity.isExpired()) continue
            val sent = bridge.broadcast(entity.toSosProtocolMessage())
            if (sent > 0) {
                retried++
                sosDao.advanceLocalStatus(entity.id, LocalDeliveryStatus.SENDING)
            }
        }
        val settings = preferences.settings.value
        retried += extendedCoordinator?.retryPendingChatsAndMedia(
            ownDeviceId = settings.deviceId,
            ownName = settings.displayName,
            bridge = bridge
        ) ?: 0
        return retried
    }

    suspend fun createAndSendSos(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        location: GeoLocation?,
        priorityOverride: Int? = null,
        localAttachmentUri: String? = null,
        voiceNotePath: String? = null,
        voiceNoteDurationSec: Int = 0
    ): SosEntity {
        val settings = preferences.settings.value
        val safePeople = peopleCount.coerceIn(1, 10_000)
        val safeInjured = injuredCount.coerceIn(0, safePeople)
        val priority = (priorityOverride ?: SeverityCalculator.calculate(category, safePeople, safeInjured))
            .coerceIn(1, 5)
        val cleanText = description.trim().ifEmpty {
            "${category.label} SOS ($safePeople affected, $safeInjured injured)"
        }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val expiresAt = now + ProtocolConstants.DEFAULT_EXPIRATION_MS
        val initialRelayCsv = SosEntity.encodeCsv(listOf(settings.displayName))
        val beaconTag = BleEmergencyBeaconCodec.deriveBeaconTagHex(id)
        activeBridge?.markLocalBeaconTag(beaconTag)
        val shouldAdvertiseBeacon = settings.bleDiscoveryEnabled

        val preparedPhotoPath = localAttachmentUri?.let {
            mediaManager.prepareCompressedPhoto(it).getOrNull()?.absolutePath ?: it
        }

        val initialEntity = SosEntity(
            id = id,
            originDeviceId = settings.deviceId,
            senderName = settings.displayName,
            createdAtMs = now,
            ttl = settings.defaultTtl.coerceIn(0, ProtocolConstants.MAX_TTL),
            priority = priority,
            category = category,
            peopleCount = safePeople,
            injuredCount = safeInjured,
            description = cleanText,
            latitude = location?.lat,
            longitude = location?.lng,
            locationAccuracy = location?.acc,
            locationAltitude = location?.alt,
            isMine = true,
            localStatus = LocalDeliveryStatus.CREATED,
            ackStatus = AckStatus.NONE,
            cloudStatus = CloudSyncStatus.PENDING,
            expiresAtMs = expiresAt,
            relayPathCsv = initialRelayCsv,
            localAttachmentUri = preparedPhotoPath,
            voiceNoteUri = voiceNotePath,
            voiceNoteDurationSec = voiceNoteDurationSec,
            beaconBroadcasted = shouldAdvertiseBeacon,
            notificationState = NotificationLifecycleState.ACKNOWLEDGED,
            alertSilenced = true
        )

        sosDao.insertIgnore(initialEntity)
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = id,
                direction = "CREATED",
                peerAddressOrName = settings.displayName,
                summary = "${category.label} SOS saved locally (P$priority, $safePeople affected)"
            )
        )

        if (shouldAdvertiseBeacon) {
            syncActiveEmergencyBeacons()
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "BLE_BEACON",
                    peerAddressOrName = BleEmergencyBeaconCodec.deriveSenderTag(settings.deviceId),
                    summary = "Broadcasting BLE emergency beacon (${category.label} P$priority, tag=${beaconTag.take(8)})"
                )
            )
        }

        val wire = initialEntity.toSosProtocolMessage()
        val sentPeers = activeBridge?.broadcast(wire) ?: 0
        // Send voice/photo chunks after urgent text SOS so media never delays emergency delivery
        if (!voiceNotePath.isNullOrBlank()) {
            val vFile = java.io.File(voiceNotePath)
            if (vFile.exists()) {
                val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                    id, vFile, "VOICE_NOTE", "audio/mp4", voiceNoteDurationSec.coerceAtLeast(1), settings.deviceId, settings.displayName, initialEntity.ttl
                )
                extendedDao?.upsertMediaTransfer(transfer)
                frames.forEach { activeBridge?.broadcast(it) }
            }
        }
        if (!preparedPhotoPath.isNullOrBlank()) {
            val pFile = java.io.File(preparedPhotoPath)
            if (pFile.exists()) {
                val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                    id, pFile, "PHOTO", "image/jpeg", 0, settings.deviceId, settings.displayName, initialEntity.ttl
                )
                extendedDao?.upsertMediaTransfer(transfer)
                frames.forEach { activeBridge?.broadcast(it) }
            }
        }
        if (sentPeers > 0) {
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.SENDING)
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "SENDING",
                    peerAddressOrName = "$sentPeers Wi-Fi Direct peer(s)",
                    summary = "Sent SOS over TCP port 8888"
                )
            )
        } else {
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.QUEUED)
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "QUEUED",
                    peerAddressOrName = "Local Store",
                    summary = "Queued offline — will retry automatically when a peer connects"
                )
            )
        }

        if (settings.autoCloudSyncEnabled) {
            enqueueSyncFn(appContext)
        }
        return sosDao.getById(id) ?: initialEntity
    }

    suspend fun sendAcknowledgement(
        sosId: String,
        ackStatus: AckStatus,
        note: String?
    ): Boolean {
        if (ackStatus != AckStatus.RESPONDER_ACK && ackStatus != AckStatus.RESOLVED) return false
        val settings = preferences.settings.value
        val now = System.currentTimeMillis()
        val ackId = UUID.randomUUID().toString()
        val applied = sosDao.applyAckMonotonic(
            sosId = sosId,
            ackStatus = ackStatus,
            ackMessageId = ackId,
            ackBy = settings.displayName,
            ackNote = note?.trim()?.takeIf { it.isNotEmpty() },
            ackAtMs = now
        )
        if (!applied) return false

        val notifState = if (ackStatus == AckStatus.RESOLVED) {
            NotificationLifecycleState.RESOLVED
        } else {
            NotificationLifecycleState.RESPONDER_ACK
        }
        sosDao.updateNotificationState(sosId, notifState, silenced = true)
        ResQNetMeshService.silenceAlert(appContext, sosId, BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId))

        val ackWire = ProtocolMessage(
            id = ackId,
            type = MessageType.ACK.name,
            origin = settings.deviceId,
            name = settings.displayName,
            ts = now,
            ttl = settings.defaultTtl.coerceIn(0, ProtocolConstants.MAX_TTL),
            ref = sosId,
            ackStatus = ackStatus.name,
            text = note?.trim()?.takeIf { it.isNotEmpty() },
            relayPath = listOf(settings.displayName)
        )

        val sentCount = activeBridge?.broadcast(ackWire) ?: 0
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = ackId,
                direction = "ACK_SENT",
                peerAddressOrName = "$sentCount peer(s)",
                summary = "${ackStatus.name} for SOS ${sosId.take(8)}"
            )
        )

        if (ackStatus == AckStatus.RESOLVED) {
            activeBridge?.markBeaconResolvedOrDownloaded(BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId))
        }
        syncActiveEmergencyBeacons()

        if (settings.autoCloudSyncEnabled) {
            enqueueSyncFn(appContext)
        }
        return true
    }

    suspend fun onBleEmergencyDetected(detection: BleEmergencyDetection) {
        bleDetectedTags.add(detection.beaconTagHex)
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = "ble-${detection.beaconTagHex}",
                direction = "BLE_DETECTED",
                peerAddressOrName = detection.senderTag,
                summary = "BLE emergency alert detected (${detection.category.label} P${detection.priority}, RSSI ${detection.rssi} dBm)"
            )
        )
    }

    fun wasBeaconDetectedBeforeSos(sosId: String): Boolean =
        bleDetectedTags.contains(BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId))

    suspend fun syncActiveEmergencyBeacons() {
        val bridge = activeBridge ?: return
        val settings = preferences.settings.value
        val allKnownTags = sosDao.getAllIds().map { BleEmergencyBeaconCodec.deriveBeaconTagHex(it) }
        bridge.syncKnownBeaconTags(allKnownTags)

        if (!settings.bleDiscoveryEnabled) {
            bridge.updateEmergencyBeacons(emptyList())
            return
        }
        val active = sosDao.getActiveSosForBeacon(System.currentTimeMillis())
        val specs = active.mapNotNull { entity ->
            if (!entity.isMine && (!settings.autoForwardEnabled || entity.ttl <= 0)) {
                null
            } else {
                if (entity.isMine) {
                    bridge.markLocalBeaconTag(BleEmergencyBeaconCodec.deriveBeaconTagHex(entity.id))
                }
                val spec = BleBeaconBroadcastSpec(
                    sosId = entity.id,
                    category = entity.category,
                    priority = entity.priority,
                    ttl = entity.ttl,
                    isRelayed = !entity.isMine || entity.hopCount > 0,
                    originDeviceId = entity.originDeviceId,
                    createdAtMs = entity.createdAtMs
                )
                if (!entity.beaconBroadcasted) {
                    sosDao.markBeaconBroadcasted(entity.id)
                }
                spec
            }
        }
        bridge.updateEmergencyBeacons(specs)
    }

    suspend fun onInboundProtocolMessage(
        message: ProtocolMessage,
        fromSocketId: String,
        fromIp: String
    ) {
        val settings = preferences.settings.value
        val now = System.currentTimeMillis()
        if (ProtocolCodec.isExpired(message, now)) {
            return
        }

        when (MessageType.fromWire(message.type)) {
            MessageType.SOS -> {
                val category = EmergencyCategory.fromWire(message.cat) ?: EmergencyCategory.OTHER
                val people = (message.people ?: 1).coerceIn(1, 10_000)
                val injured = (message.injured ?: 0).coerceIn(0, people)
                val prio = (message.prio ?: SeverityCalculator.calculate(category, people, injured)).coerceIn(1, 5)
                val initialAck = AckStatus.fromWire(message.ackStatus) ?: AckStatus.NONE
                val initialLocal = when (initialAck) {
                    AckStatus.RESOLVED -> LocalDeliveryStatus.RESOLVED
                    AckStatus.RESPONDER_ACK -> LocalDeliveryStatus.ACKNOWLEDGED
                    AckStatus.NONE -> LocalDeliveryStatus.DELIVERED_TO_PEER
                }

                val incomingPath = message.relayPath.orEmpty()
                    .ifEmpty { listOf(message.name ?: message.origin) }
                val updatedPath = if (incomingPath.lastOrNull() == settings.displayName) {
                    incomingPath
                } else {
                    (incomingPath + settings.displayName).takeLast(16)
                }
                val hopCount = (updatedPath.size - 1).coerceAtLeast(1)
                val remainingTtlAfterHop = (message.ttl - 1).coerceAtLeast(0)
                val sourceLabel = incomingPath.lastOrNull() ?: message.name ?: fromIp
                val viaRelay = hopCount > 1
                val beaconTag = BleEmergencyBeaconCodec.deriveBeaconTagHex(message.id)
                val seenViaBle = bleDetectedTags.contains(beaconTag)
                activeBridge?.markBeaconResolvedOrDownloaded(beaconTag)

                val entity = SosEntity(
                    id = message.id,
                    protocolVersion = message.v,
                    messageType = MessageType.SOS,
                    originDeviceId = message.origin,
                    senderName = message.name,
                    createdAtMs = message.ts,
                    ttl = remainingTtlAfterHop,
                    priority = prio,
                    category = category,
                    peopleCount = people,
                    injuredCount = injured,
                    description = message.text.orEmpty(),
                    latitude = message.loc?.lat,
                    longitude = message.loc?.lng,
                    locationAccuracy = message.loc?.acc,
                    isMine = false,
                    localStatus = initialLocal,
                    ackStatus = initialAck,
                    cloudStatus = CloudSyncStatus.PENDING,
                    hopCount = hopCount,
                    forwardedFrom = sourceLabel,
                    deliveredAtMs = now,
                    expiresAtMs = message.expiresAt ?: (maxOf(now, message.ts) + ProtocolConstants.DEFAULT_EXPIRATION_MS),
                    relayPathCsv = SosEntity.encodeCsv(updatedPath),
                    reachedDevicesCsv = SosEntity.encodeCsv(listOf(settings.displayName)),
                    forwardedThroughRelay = viaRelay,
                    s3AttachmentKey = message.attachmentKey,
                    beaconBroadcasted = false,
                    detectedViaBle = seenViaBle
                )

                val rowId = sosDao.insertIgnore(entity)
                if (rowId == -1L) {
                    if (seenViaBle) sosDao.markDetectedViaBle(message.id)
                    return
                }

                syncActiveEmergencyBeacons()

                _incomingSosAlerts.emit(entity)
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = if (viaRelay) "RELAY_RECEIVED" else "RECEIVED",
                        peerAddressOrName = sourceLabel,
                        summary = "Received ${category.label} SOS (path=${updatedPath.joinToString("->")})"
                    )
                )

                // Send HAVE receipt (ttl=1 allows 1-hop relay receipt propagation back to origin!)
                val haveReceipt = ProtocolMessage(
                    type = MessageType.HAVE.name,
                    origin = settings.deviceId,
                    name = settings.displayName,
                    ttl = 1,
                    haveIds = listOf(message.id),
                    reachedDevices = listOf(settings.displayName)
                )
                activeBridge?.sendToSocket(fromSocketId, haveReceipt)

                // Multi-hop relay to all other connected sockets in this P2P group (excluding source)
                if (settings.autoForwardEnabled) {
                    val forwarded = ProtocolCodec.decrementForForward(
                        msg = message,
                        relayNodeLabel = settings.displayName,
                        nowMs = now
                    )
                    if (forwarded != null) {
                        val fwdCount = activeBridge?.broadcast(
                            forwarded,
                            excludeSocketId = fromSocketId,
                            isForward = true
                        ) ?: 0
                        if (fwdCount > 0) {
                            sosDao.incrementForwardedToCount(message.id, fwdCount)
                            sosDao.insertEvent(
                                PeerEventEntity(
                                    messageId = message.id,
                                    direction = "FORWARDED",
                                    peerAddressOrName = "$fwdCount peer(s)",
                                    summary = "Multi-hop relay (ttl=${forwarded.ttl}, path=${forwarded.relayPath?.joinToString("->")})"
                                )
                            )
                        }
                    }
                }

                if (settings.autoCloudSyncEnabled) {
                    enqueueSyncFn(appContext)
                }
            }

            MessageType.ACK -> {
                val ref = message.ref ?: return
                val ackStatus = AckStatus.fromWire(message.ackStatus) ?: return
                val responderLabel = message.name ?: message.origin
                val applied = sosDao.applyAckMonotonic(
                    sosId = ref,
                    ackStatus = ackStatus,
                    ackMessageId = message.id,
                    ackBy = responderLabel,
                    ackNote = message.text,
                    ackAtMs = message.ts
                )
                if (!applied) return

                if (ackStatus == AckStatus.RESOLVED) {
                    activeBridge?.markBeaconResolvedOrDownloaded(BleEmergencyBeaconCodec.deriveBeaconTagHex(ref))
                    syncActiveEmergencyBeacons()
                }
                sosDao.recordReachedDevices(ref, listOf(responderLabel), viaRelay = message.relayPath.orEmpty().size > 1)
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = "ACK_RECEIVED",
                        peerAddressOrName = responderLabel,
                        summary = "Received ${ackStatus.name} for ${ref.take(8)}"
                    )
                )

                if (settings.autoForwardEnabled) {
                    val forwarded = ProtocolCodec.decrementForForward(
                        msg = message,
                        relayNodeLabel = settings.displayName,
                        nowMs = now
                    )
                    if (forwarded != null) {
                        activeBridge?.broadcast(
                            forwarded,
                            excludeSocketId = fromSocketId,
                            isForward = true
                        )
                    }
                }

                if (settings.autoCloudSyncEnabled) {
                    enqueueSyncFn(appContext)
                }
            }

            MessageType.HAVE -> {
                val reached = (message.reachedDevices.orEmpty() + listOfNotNull(message.name ?: message.origin))
                    .distinct()
                var anyUpdated = false
                message.haveIds.orEmpty().forEach { knownId ->
                    val adv = sosDao.advanceLocalStatus(knownId, LocalDeliveryStatus.DELIVERED_TO_PEER)
                    val rec = sosDao.recordReachedDevices(
                        id = knownId,
                        deviceLabels = reached,
                        viaRelay = message.ttl == 0 && reached.any { it != (message.name ?: message.origin) }
                    )
                    extendedDao?.updateChatDeliveryStatus(knownId, "DELIVERED")
                    if (adv || rec) anyUpdated = true
                }
                // Propagate HAVE receipt 1 hop back so Device A learns Device C received via Device B
                if (anyUpdated && message.ttl > 0 && settings.autoForwardEnabled) {
                    val relayHave = message.copy(ttl = 0, reachedDevices = reached)
                    activeBridge?.broadcast(relayHave, excludeSocketId = fromSocketId, isForward = true)
                }
            }

            else -> {
                extendedCoordinator?.handleExtendedInbound(
                    message = message,
                    ownDeviceId = settings.deviceId,
                    ownName = settings.displayName,
                    fromSocketId = fromSocketId,
                    autoForward = settings.autoForwardEnabled,
                    bridge = activeBridge
                )
            }
        }
    }

    suspend fun markSosReadAndSilence(sosId: String) {
        sosDao.updateNotificationState(sosId, NotificationLifecycleState.READ, silenced = true)
        ResQNetMeshService.silenceAlert(appContext, sosId, BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId))
    }

    suspend fun sendWifiDirectEmergencyMessage(
        recipientDeviceId: String?,
        text: String,
        location: GeoLocation? = null
    ): ChatMessageEntity? {
        val coord = extendedCoordinator ?: return null
        val settings = preferences.settings.value
        return coord.sendWifiDirectEmergency(
            senderId = settings.deviceId,
            senderName = settings.displayName,
            recipientDeviceId = recipientDeviceId,
            textBody = text,
            location = location,
            bridge = activeBridge
        )
    }

    suspend fun markConversationRead(conversationId: String) {
        extendedDao?.markConversationRead(conversationId)
    }

    suspend fun sendDirectMessage(
        recipientDeviceId: String,
        text: String?,
        voicePath: String? = null,
        voiceDurationSec: Int = 0,
        photoUri: String? = null,
        location: GeoLocation? = null
    ): ChatMessageEntity? {
        val coord = extendedCoordinator ?: return null
        val settings = preferences.settings.value
        return coord.createDirectTextOrMedia(
            senderId = settings.deviceId,
            senderName = settings.displayName,
            recipientDeviceId = recipientDeviceId,
            textBody = text,
            voiceFilePath = voicePath,
            voiceDurationSec = voiceDurationSec,
            photoUriOrPath = photoUri,
            location = location,
            ttl = settings.defaultTtl,
            bridge = activeBridge
        )
    }

    suspend fun createOrJoinGroup(groupId: String, groupName: String, memberIds: List<String>): EmergencyGroupEntity? {
        val coord = extendedCoordinator ?: return null
        return coord.createOrUpdateGroup(groupId, groupName, preferences.settings.value.deviceId, memberIds)
    }

    suspend fun sendGroupMessage(
        groupId: String,
        groupName: String,
        text: String?,
        voicePath: String? = null,
        voiceDurationSec: Int = 0,
        photoUri: String? = null,
        location: GeoLocation? = null
    ): ChatMessageEntity? {
        val coord = extendedCoordinator ?: return null
        val settings = preferences.settings.value
        return coord.sendGroupMessage(
            senderId = settings.deviceId,
            senderName = settings.displayName,
            groupId = groupId,
            groupName = groupName,
            textBody = text,
            voiceFilePath = voicePath,
            voiceDurationSec = voiceDurationSec,
            photoUriOrPath = photoUri,
            location = location,
            ttl = settings.defaultTtl,
            bridge = activeBridge
        )
    }

    suspend fun sendSafeCheckIn(note: String, location: GeoLocation?): ChatMessageEntity? {
        val coord = extendedCoordinator ?: return null
        val settings = preferences.settings.value
        return coord.sendSafeCheckIn(settings.deviceId, settings.displayName, note, location, activeBridge)
    }

    suspend fun broadcastHeartbeat(location: GeoLocation?, batteryPct: Int?) {
        val settings = preferences.settings.value
        val now = System.currentTimeMillis()
        if (location != null) {
            extendedDao?.insertLocationPoint(
                LocationHistoryEntity(
                    deviceId = settings.deviceId,
                    lat = location.lat,
                    lng = location.lng,
                    accuracyMeters = location.acc,
                    altitude = location.alt,
                    isLastKnown = location.isLastKnown == true,
                    recordedAtMs = now
                )
            )
        }
        val hb = ProtocolMessage(
            id = "hb-${settings.deviceId}-$now",
            type = MessageType.HEARTBEAT.name,
            origin = settings.deviceId,
            name = settings.displayName,
            ts = now,
            ttl = 1,
            loc = location,
            batteryPct = batteryPct,
            disasterMode = settings.disasterModeEnabled
        )
        activeBridge?.broadcast(hb)
    }

    suspend fun checkMissingDevices(): List<DeviceHeartbeatEntity> {
        val coord = extendedCoordinator ?: return emptyList()
        val settings = preferences.settings.value
        val alerts = coord.evaluateMissingDevicesAndEmitAlerts(
            settings.deviceId,
            settings.displayName,
            settings.disasterModeEnabled,
            activeBridge
        )
        alerts.forEach { _missingDeviceAlerts.tryEmit(it) }
        return alerts
    }

    suspend fun saveEmergencyCard(card: EmergencyCardEntity) {
        extendedDao?.upsertEmergencyCard(card.copy(deviceId = preferences.settings.value.deviceId, updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun claimSosAssignment(sosId: String, status: String = "EN_ROUTE", note: String? = null) {
        val settings = preferences.settings.value
        sosDao.updateResponderClaim(sosId, settings.deviceId, settings.displayName, status)
        val wire = ProtocolMessage(
            id = "claim-${UUID.randomUUID().toString().take(8)}",
            type = MessageType.RESPONDER_CLAIM.name,
            origin = settings.deviceId,
            name = settings.displayName,
            ttl = settings.defaultTtl,
            ref = sosId,
            claimStatus = status,
            text = note
        )
        activeBridge?.broadcast(wire)
        val url = settings.springBootApiUrl.ifBlank { settings.cloudApiUrl }
        if (url.isNotBlank()) {
            cloudApiClient.claimSos(
                url,
                settings.cloudApiKey,
                com.resqnet.app.data.remote.ResponderClaimBody(
                    sosId = sosId,
                    responderDeviceId = settings.deviceId,
                    responderName = settings.displayName,
                    status = status,
                    note = note
                )
            )
        }
    }

    suspend fun syncPendingReportsToCloud(): SyncRunOutcome {
        val settings = preferences.settings.value
        val baseUrl = settings.cloudApiUrl.trim()
        val springUrl = settings.springBootApiUrl.trim()
        val apiKey = settings.cloudApiKey.trim()
        val bearer = settings.cognitoIdToken.trim()

        if (baseUrl.isBlank() && springUrl.isBlank()) {
            val msg = "Cloud backend URL not configured in Profile/Settings"
            _lastSyncSummary.value = msg
            return SyncRunOutcome(0, 0, shouldRetryLater = false, message = msg)
        }

        val pending = sosDao.getPendingCloudSync()
        val unsyncedChats = extendedDao?.getUnsyncedChats().orEmpty()
        val heartbeats = extendedDao?.getAllHeartbeats().orEmpty()

        if (pending.isEmpty() && unsyncedChats.isEmpty() && heartbeats.isEmpty()) {
            val msg = "All local reports are synced with cloud"
            _lastSyncSummary.value = msg
            return SyncRunOutcome(0, 0, shouldRetryLater = false, message = msg)
        }

        // 0. Preferred Java Spring Boot batch sync (/v1/sync/batch) when configured, keeping AWS API Gateway fallback
        if (springUrl.isNotBlank()) {
            val sosAndAcks = mutableListOf<ProtocolMessage>()
            for (entity in pending) {
                var cur = entity
                if (!cur.localAttachmentUri.isNullOrBlank() && cur.s3AttachmentKey.isNullOrBlank()) {
                    tryUploadAttachmentToS3(springUrl, apiKey, cur)?.let { key ->
                        sosDao.updateAttachmentKey(cur.id, key)
                        cur = cur.copy(s3AttachmentKey = key)
                    }
                }
                if (!cur.voiceNoteUri.isNullOrBlank() && cur.voiceNoteKey.isNullOrBlank()) {
                    tryUploadFileToS3(springUrl, apiKey, cur.id, cur.voiceNoteUri!!, "audio/mp4")?.let { key ->
                        sosDao.updateVoiceNoteKey(cur.id, key)
                        cur = cur.copy(voiceNoteKey = key)
                    }
                }
                sosAndAcks += cur.toSosProtocolMessage()
                cur.toAckProtocolMessage()?.let { sosAndAcks += it }
            }
            val batchReq = com.resqnet.app.data.remote.SyncBatchRequestBody(
                sosAndAcks = sosAndAcks,
                messages = unsyncedChats.map { c ->
                    com.resqnet.app.data.remote.SyncBatchMessageBody(
                        messageId = c.messageId,
                        channelType = c.channelType,
                        conversationId = c.conversationId,
                        senderDeviceId = c.senderDeviceId,
                        senderName = c.senderName,
                        recipientDeviceId = c.recipientDeviceId,
                        groupId = c.groupId,
                        contentType = c.contentType,
                        textBody = c.textBody,
                        mediaId = c.mediaId,
                        latitude = c.latitude,
                        longitude = c.longitude,
                        encrypted = c.encrypted,
                        sentAtMs = c.sentAtMs
                    )
                },
                heartbeats = heartbeats.map { h ->
                    com.resqnet.app.data.remote.SyncBatchHeartbeatBody(
                        deviceId = h.deviceId,
                        displayName = h.displayName,
                        lastLat = h.lastLat,
                        lastLng = h.lastLng,
                        accuracyMeters = h.accuracyMeters,
                        batteryPercent = h.batteryPercent,
                        disasterModeActive = h.disasterModeActive,
                        reachabilityStatus = h.reachabilityStatus,
                        safetyStatus = h.safetyStatus,
                        lastSeenMs = h.lastSeenMs
                    )
                }
            )
            val batchResult = cloudApiClient.syncBatch(springUrl, apiKey, bearer, batchReq)
            val batchOk = batchResult.getOrNull()
            if (batchOk != null && batchOk.ok) {
                val doneMs = System.currentTimeMillis()
                pending.forEach { e ->
                    sosDao.updateCloudStatus(
                        id = e.id,
                        status = CloudSyncStatus.SYNCED_TO_AWS,
                        error = null,
                        retryCount = e.cloudRetryCount,
                        attemptMs = doneMs,
                        syncedAtMs = doneMs
                    )
                    sosDao.insertEvent(
                        PeerEventEntity(
                            messageId = e.id,
                            direction = "CLOUD_SYNC",
                            peerAddressOrName = "Spring Boot Backend",
                            summary = "Batch synced (msgs=${batchOk.messagesSaved}, hb=${batchOk.heartbeatsSaved})"
                        )
                    )
                }
                if (unsyncedChats.isNotEmpty()) {
                    extendedDao?.markChatsSynced(unsyncedChats.map { it.messageId })
                }
                val summary = "Spring Boot synced ${pending.size} SOS, ${unsyncedChats.size} chat(s), ${heartbeats.size} heartbeat(s)"
                _lastSyncSummary.value = summary
                return SyncRunOutcome(pending.size, 0, shouldRetryLater = false, message = summary)
            }
            if (baseUrl.isBlank()) {
                val errMsg = batchResult.exceptionOrNull()?.message ?: "Spring Boot backend unreachable"
                _lastSyncSummary.value = "Spring Boot sync pending: $errMsg"
                return SyncRunOutcome(0, pending.size, shouldRetryLater = true, message = errMsg)
            }
        }

        if (pending.isEmpty()) {
            val msg = "All local SOS reports are synced with AWS"
            _lastSyncSummary.value = msg
            return SyncRunOutcome(0, 0, shouldRetryLater = false, message = msg)
        }

        var synced = 0
        var failed = 0
        var retryLater = false

        for (entity in pending) {
            val attemptNow = System.currentTimeMillis()
            sosDao.updateCloudStatus(
                id = entity.id,
                status = CloudSyncStatus.SYNCING,
                error = null,
                retryCount = entity.cloudRetryCount,
                attemptMs = attemptNow,
                syncedAtMs = null
            )

            // 1. Optional S3 photo + voice-note attachment upload when internet is available
            var currentEntity = entity
            if (!currentEntity.localAttachmentUri.isNullOrBlank() && currentEntity.s3AttachmentKey.isNullOrBlank()) {
                val uploadedKey = tryUploadAttachmentToS3(baseUrl, apiKey, currentEntity)
                if (uploadedKey != null) {
                    sosDao.updateAttachmentKey(currentEntity.id, uploadedKey)
                    currentEntity = currentEntity.copy(s3AttachmentKey = uploadedKey)
                }
            }
            if (!currentEntity.voiceNoteUri.isNullOrBlank() && currentEntity.voiceNoteKey.isNullOrBlank()) {
                val uploadedVoiceKey = tryUploadFileToS3(baseUrl, apiKey, currentEntity.id, currentEntity.voiceNoteUri!!, "audio/mp4")
                if (uploadedVoiceKey != null) {
                    sosDao.updateVoiceNoteKey(currentEntity.id, uploadedVoiceKey)
                    currentEntity = currentEntity.copy(voiceNoteKey = uploadedVoiceKey)
                }
            }

            // 2. Upload canonical SOS payload
            val sosResult = cloudApiClient.uploadMessage(
                baseUrl = baseUrl,
                apiKey = apiKey,
                message = currentEntity.toSosProtocolMessage(),
                bearerToken = bearer
            )
            when (sosResult) {
                is CloudCallResult.Success -> {
                    val ackMsg = currentEntity.toAckProtocolMessage()
                    val ackOk = if (ackMsg != null) {
                        when (val ackRes = cloudApiClient.uploadMessage(baseUrl, apiKey, ackMsg, bearer)) {
                            is CloudCallResult.Success -> true
                            is CloudCallResult.ClientError -> {
                                sosDao.updateCloudStatus(
                                    id = currentEntity.id,
                                    status = CloudSyncStatus.FAILED,
                                    error = "ACK rejected (${ackRes.code}): ${ackRes.message}",
                                    retryCount = currentEntity.cloudRetryCount + 1,
                                    attemptMs = System.currentTimeMillis(),
                                    syncedAtMs = null
                                )
                                false
                            }
                            is CloudCallResult.TransientFailure -> {
                                retryLater = true
                                sosDao.updateCloudStatus(
                                    id = currentEntity.id,
                                    status = CloudSyncStatus.FAILED,
                                    error = ackRes.message,
                                    retryCount = currentEntity.cloudRetryCount + 1,
                                    attemptMs = System.currentTimeMillis(),
                                    syncedAtMs = null
                                )
                                false
                            }
                        }
                    } else {
                        true
                    }

                    if (ackOk) {
                        synced++
                        val doneMs = System.currentTimeMillis()
                        sosDao.updateCloudStatus(
                            id = currentEntity.id,
                            status = CloudSyncStatus.SYNCED_TO_AWS,
                            error = null,
                            retryCount = currentEntity.cloudRetryCount,
                            attemptMs = doneMs,
                            syncedAtMs = doneMs
                        )
                        sosDao.insertEvent(
                            PeerEventEntity(
                                messageId = currentEntity.id,
                                direction = "CLOUD_SYNC",
                                peerAddressOrName = "AWS API Gateway",
                                summary = "Synced (${sosResult.status}, SNS=${sosResult.snsPublished})"
                            )
                        )
                    } else {
                        failed++
                    }
                }

                is CloudCallResult.ClientError -> {
                    failed++
                    sosDao.updateCloudStatus(
                        id = currentEntity.id,
                        status = CloudSyncStatus.FAILED,
                        error = "Rejected (${sosResult.code}): ${sosResult.message}",
                        retryCount = currentEntity.cloudRetryCount + 1,
                        attemptMs = System.currentTimeMillis(),
                        syncedAtMs = null
                    )
                }

                is CloudCallResult.TransientFailure -> {
                    failed++
                    retryLater = true
                    sosDao.updateCloudStatus(
                        id = currentEntity.id,
                        status = CloudSyncStatus.FAILED,
                        error = sosResult.message,
                        retryCount = currentEntity.cloudRetryCount + 1,
                        attemptMs = System.currentTimeMillis(),
                        syncedAtMs = null
                    )
                }
            }
        }

        val summary = "Synced $synced report(s)" + if (failed > 0) ", $failed failed" else ""
        _lastSyncSummary.value = summary
        return SyncRunOutcome(synced, failed, retryLater, summary)
    }

    private suspend fun tryUploadAttachmentToS3(
        baseUrl: String,
        apiKey: String,
        entity: SosEntity
    ): String? {
        val uriStr = entity.localAttachmentUri ?: return null
        return tryUploadFileToS3(baseUrl, apiKey, entity.id, uriStr, null)
    }

    private suspend fun tryUploadFileToS3(
        baseUrl: String,
        apiKey: String,
        sosId: String,
        uriStr: String,
        forcedContentType: String?
    ): String? {
        return runCatching {
            val uri = Uri.parse(uriStr)
            val isFilePath = uri.scheme == null || uri.scheme == "file"
            val bytes = if (isFilePath) {
                val f = java.io.File(uri.path ?: uriStr)
                if (!f.exists()) return null
                f.readBytes()
            } else {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.readBytes()
                } ?: return null
            }
            if (bytes.isEmpty() || bytes.size > 5 * 1024 * 1024) return null
            val contentType = forcedContentType
                ?: if (isFilePath && uriStr.endsWith(".m4a", ignoreCase = true)) "audio/mp4"
                else appContext.contentResolver.getType(uri) ?: "image/jpeg"

            val presign = cloudApiClient.requestPresignedUpload(baseUrl, apiKey, sosId, contentType)
                .getOrThrow()
            cloudApiClient.uploadToPresignedUrl(presign.uploadUrl, bytes, contentType).getOrThrow()
            presign.objectKey
        }.getOrNull()
    }

    suspend fun insertSyntheticDrillSos(): SosEntity {
        val settings = preferences.settings.value
        val id = "demo-${UUID.randomUUID().toString().take(12)}"
        val entity = SosEntity(
            id = id,
            originDeviceId = settings.deviceId,
            senderName = "[DRILL] ${settings.displayName}",
            createdAtMs = System.currentTimeMillis(),
            ttl = 3,
            priority = 5,
            category = EmergencyCategory.TRAPPED,
            peopleCount = 3,
            injuredCount = 1,
            description = "[SYNTHETIC DRILL] Simulated basement flood entrapment for training & verification.",
            latitude = 24.8607,
            longitude = 67.0011,
            locationAccuracy = 15f,
            isMine = true,
            localStatus = LocalDeliveryStatus.QUEUED,
            ackStatus = AckStatus.NONE,
            cloudStatus = CloudSyncStatus.PENDING,
            relayPathCsv = SosEntity.encodeCsv(listOf(settings.displayName))
        )
        sosDao.insertIgnore(entity)
        return entity
    }

    suspend fun clearSyntheticDrills() {
        sosDao.deleteSyntheticDemos()
    }

    fun triggerManualCloudSync() {
        enqueueSyncFn(appContext)
    }
}
