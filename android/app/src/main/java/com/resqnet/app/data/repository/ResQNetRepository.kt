package com.resqnet.app.data.repository

import android.content.Context
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.local.SosDao
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.remote.CloudCallResult
import com.resqnet.app.data.remote.CloudSyncWorker
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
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
}

class ResQNetRepository(
    private val appContext: Context,
    private val sosDao: SosDao,
    private val preferences: AppPreferences,
    private val cloudApiClient: CloudApiClient,
    private val enqueueSyncFn: (Context) -> Unit = { CloudSyncWorker.enqueue(it) }
) {
    private val _transportState = MutableStateFlow(MeshTransportState())
    val transportState: StateFlow<MeshTransportState> = _transportState.asStateFlow()

    private val _lastSyncSummary = MutableStateFlow("Waiting for pending reports")
    val lastSyncSummary: StateFlow<String> = _lastSyncSummary.asStateFlow()

    private val _incomingSosAlerts = MutableSharedFlow<SosEntity>(extraBufferCapacity = 16)
    val incomingSosAlerts: SharedFlow<SosEntity> = _incomingSosAlerts.asSharedFlow()

    @Volatile
    private var activeBridge: MeshTransportBridge? = null

    fun observeAllByPriority(): Flow<List<SosEntity>> = sosDao.observeAllByPriority()
    fun observeAllByNewest(): Flow<List<SosEntity>> = sosDao.observeAllByNewest()
    fun observeById(id: String): Flow<SosEntity?> = sosDao.observeById(id)
    fun observeRecentEvents(limit: Int = 100): Flow<List<PeerEventEntity>> =
        sosDao.observeRecentEvents(limit)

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
     * Store-and-forward delta exchange when a peer connects and exchanges HAVE inventories:
     * - Locally created SOS/ACK are always sent to peers missing them.
     * - Received SOS from other peers are forwarded ONLY if autoForward is enabled and TTL > 0,
     *   decrementing TTL to prevent loops and tracking forwardedToCount.
     */
    suspend fun getMessagesForSync(missingIds: List<String>): List<ProtocolMessage> {
        val settings = preferences.settings.value
        val entities = sosDao.getByIds(missingIds.take(100))
        val out = mutableListOf<ProtocolMessage>()
        for (entity in entities) {
            if (entity.isMine) {
                out += entity.toSosProtocolMessage()
                entity.toAckProtocolMessage()?.let { out += it }
                if (entity.localStatus == LocalDeliveryStatus.CREATED || entity.localStatus == LocalDeliveryStatus.QUEUED) {
                    sosDao.advanceLocalStatus(entity.id, LocalDeliveryStatus.SENDING)
                }
            } else if (settings.autoForwardEnabled && entity.ttl > 0) {
                val decremented = ProtocolCodec.decrementForForward(entity.toSosProtocolMessage())
                if (decremented != null) {
                    out += decremented
                    entity.toAckProtocolMessage()?.let { out += it }
                    sosDao.incrementForwardedToCount(entity.id, 1)
                    sosDao.insertEvent(
                        PeerEventEntity(
                            messageId = entity.id,
                            direction = "FORWARDED",
                            peerAddressOrName = "New P2P Peer",
                            summary = "Store-and-forward relay (ttl=${decremented.ttl})"
                        )
                    )
                }
            }
        }
        return out
    }

    suspend fun createAndSendSos(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        location: GeoLocation?,
        priorityOverride: Int? = null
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
            isMine = true,
            localStatus = LocalDeliveryStatus.CREATED,
            ackStatus = AckStatus.NONE,
            cloudStatus = CloudSyncStatus.PENDING
        )

        sosDao.insertIgnore(initialEntity)
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = id,
                direction = "CREATED",
                peerAddressOrName = settings.displayName,
                summary = "${category.label} SOS created (P$priority, $safePeople affected)"
            )
        )

        val wire = initialEntity.toSosProtocolMessage()
        val sentPeers = activeBridge?.broadcast(wire) ?: 0
        if (sentPeers > 0) {
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.SENDING)
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "SENDING",
                    peerAddressOrName = "$sentPeers Wi-Fi Direct peer(s)",
                    summary = "Transmitted SOS over TCP port 8888"
                )
            )
        } else {
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.QUEUED)
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "QUEUED",
                    peerAddressOrName = "Local Store",
                    summary = "Queued offline — will send automatically when peer connects"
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

        val ackWire = ProtocolMessage(
            id = ackId,
            type = MessageType.ACK.name,
            origin = settings.deviceId,
            name = settings.displayName,
            ts = now,
            ttl = settings.defaultTtl.coerceIn(0, ProtocolConstants.MAX_TTL),
            ref = sosId,
            ackStatus = ackStatus.name,
            text = note?.trim()?.takeIf { it.isNotEmpty() }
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

        if (settings.autoCloudSyncEnabled) {
            enqueueSyncFn(appContext)
        }
        return true
    }

    suspend fun onInboundProtocolMessage(
        message: ProtocolMessage,
        fromSocketId: String,
        fromIp: String
    ) {
        val settings = preferences.settings.value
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

                // Store remaining TTL decremented so subsequent store-and-forward respects hop bounds
                val remainingTtlAfterHop = (message.ttl - 1).coerceAtLeast(0)
                val sourceLabel = message.name ?: fromIp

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
                    hopCount = 1,
                    forwardedFrom = sourceLabel,
                    deliveredAtMs = System.currentTimeMillis()
                )

                val rowId = sosDao.insertIgnore(entity)
                if (rowId == -1L) {
                    return
                }

                _incomingSosAlerts.emit(entity)
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = "RECEIVED",
                        peerAddressOrName = sourceLabel,
                        summary = "Received ${category.label} SOS (P$prio)"
                    )
                )

                // Confirm receipt back to sender so sender marks DELIVERED_TO_PEER
                val haveReceipt = ProtocolMessage(
                    type = MessageType.HAVE.name,
                    origin = settings.deviceId,
                    name = settings.displayName,
                    ttl = 0,
                    haveIds = listOf(message.id)
                )
                activeBridge?.sendToSocket(fromSocketId, haveReceipt)

                // Immediate controlled relay to other connected sockets in this P2P group
                if (settings.autoForwardEnabled) {
                    val forwarded = ProtocolCodec.decrementForForward(message)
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
                                    summary = "Relayed SOS (remaining ttl=${forwarded.ttl})"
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
                val applied = sosDao.applyAckMonotonic(
                    sosId = ref,
                    ackStatus = ackStatus,
                    ackMessageId = message.id,
                    ackBy = message.name ?: message.origin,
                    ackNote = message.text,
                    ackAtMs = message.ts
                )
                if (!applied) return

                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = "ACK_RECEIVED",
                        peerAddressOrName = message.name ?: fromIp,
                        summary = "Received ${ackStatus.name} for ${ref.take(8)}"
                    )
                )

                if (settings.autoForwardEnabled) {
                    val forwarded = ProtocolCodec.decrementForForward(message)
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
                message.haveIds.orEmpty().forEach { knownId ->
                    sosDao.advanceLocalStatus(knownId, LocalDeliveryStatus.DELIVERED_TO_PEER)
                }
            }

            else -> Unit
        }
    }

    suspend fun syncPendingReportsToCloud(): SyncRunOutcome {
        val settings = preferences.settings.value
        val baseUrl = settings.cloudApiUrl.trim()
        val apiKey = settings.cloudApiKey.trim()

        if (baseUrl.isBlank()) {
            val msg = "AWS API Gateway URL not configured in Settings"
            _lastSyncSummary.value = msg
            return SyncRunOutcome(0, 0, shouldRetryLater = false, message = msg)
        }

        val pending = sosDao.getPendingCloudSync()
        if (pending.isEmpty()) {
            val msg = "All local reports are synced"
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

            val sosResult = cloudApiClient.uploadMessage(baseUrl, apiKey, entity.toSosProtocolMessage())
            when (sosResult) {
                is CloudCallResult.Success -> {
                    val ackMsg = entity.toAckProtocolMessage()
                    val ackOk = if (ackMsg != null) {
                        when (val ackRes = cloudApiClient.uploadMessage(baseUrl, apiKey, ackMsg)) {
                            is CloudCallResult.Success -> true
                            is CloudCallResult.ClientError -> {
                                sosDao.updateCloudStatus(
                                    id = entity.id,
                                    status = CloudSyncStatus.FAILED,
                                    error = "ACK rejected (${ackRes.code}): ${ackRes.message}",
                                    retryCount = entity.cloudRetryCount + 1,
                                    attemptMs = System.currentTimeMillis(),
                                    syncedAtMs = null
                                )
                                false
                            }
                            is CloudCallResult.TransientFailure -> {
                                retryLater = true
                                sosDao.updateCloudStatus(
                                    id = entity.id,
                                    status = CloudSyncStatus.FAILED,
                                    error = ackRes.message,
                                    retryCount = entity.cloudRetryCount + 1,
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
                            id = entity.id,
                            status = CloudSyncStatus.SYNCED_TO_AWS,
                            error = null,
                            retryCount = entity.cloudRetryCount,
                            attemptMs = doneMs,
                            syncedAtMs = doneMs
                        )
                        sosDao.insertEvent(
                            PeerEventEntity(
                                messageId = entity.id,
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
                        id = entity.id,
                        status = CloudSyncStatus.FAILED,
                        error = "Rejected (${sosResult.code}): ${sosResult.message}",
                        retryCount = entity.cloudRetryCount + 1,
                        attemptMs = System.currentTimeMillis(),
                        syncedAtMs = null
                    )
                }

                is CloudCallResult.TransientFailure -> {
                    failed++
                    retryLater = true
                    sosDao.updateCloudStatus(
                        id = entity.id,
                        status = CloudSyncStatus.FAILED,
                        error = sosResult.message,
                        retryCount = entity.cloudRetryCount + 1,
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

    suspend fun insertSyntheticDrillSos(): SosEntity {
        val settings = preferences.settings.value
        val id = "demo-${UUID.randomUUID().toString().take(12)}"
        val entity = SosEntity(
            id = id,
            originDeviceId = settings.deviceId,
            senderName = "[DRILL] ${settings.displayName}",
            createdAtMs = System.currentTimeMillis(),
            ttl = 2,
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
            cloudStatus = CloudSyncStatus.PENDING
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
