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
    @Volatile
    private var pendingDiscovery = false

    fun observeAllByPriority(): Flow<List<SosEntity>> = sosDao.observeAllByPriority()
    fun observeAllByNewest(): Flow<List<SosEntity>> = sosDao.observeAllByNewest()
    fun observeById(id: String): Flow<SosEntity?> = sosDao.observeById(id)
    fun observeRecentEvents(limit: Int = 100): Flow<List<PeerEventEntity>> =
        sosDao.observeRecentEvents(limit)

    fun setTransportBridge(bridge: MeshTransportBridge?) {
        activeBridge = bridge
        if (bridge != null && pendingDiscovery) {
            pendingDiscovery = false
            bridge.discoverPeers()
        }
    }

    suspend fun attachService(service: MeshTransportBridge) {
        setTransportBridge(service)
        service.transportState.collect { state ->
            _transportState.value = state
        }
    }

    fun detachService(service: MeshTransportBridge) {
        if (activeBridge === service) {
            activeBridge = null
        }
    }

    fun startPeerDiscovery() {
        val bridge = activeBridge
        if (bridge != null) {
            bridge.discoverPeers()
        } else {
            pendingDiscovery = true
            runCatching { ResQNetMeshService.start(appContext) }
        }
    }

    fun stopPeerDiscovery() = activeBridge?.stopDiscovery()
    fun connectToPeer(address: String, preferGroupOwner: Boolean = false) =
        activeBridge?.connectToPeer(address, preferGroupOwner)
    fun disconnectPeer() = activeBridge?.disconnectP2p()
    fun refreshP2pConnection() = activeBridge?.refreshConnectionInfo()

    suspend fun getRecentKnownIds(): List<String> = sosDao.getRecentIds(150)

    suspend fun getMessagesForSync(missingIds: List<String>): List<ProtocolMessage> {
        val entities = sosDao.getByIds(missingIds.take(100))
        val out = mutableListOf<ProtocolMessage>()
        for (entity in entities) {
            out += entity.toSosProtocolMessage()
            entity.toAckProtocolMessage()?.let { out += it }
            if (entity.localStatus == LocalDeliveryStatus.QUEUED) {
                sosDao.advanceLocalStatus(entity.id, LocalDeliveryStatus.SENT)
            }
        }
        return out
    }

    suspend fun createAndSendSos(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        location: GeoLocation?
    ): SosEntity {
        val settings = preferences.settings.value
        val safePeople = peopleCount.coerceIn(1, 10_000)
        val safeInjured = injuredCount.coerceIn(0, safePeople)
        val priority = SeverityCalculator.calculate(category, safePeople, safeInjured)
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val entity = SosEntity(
            id = id,
            originDeviceId = settings.deviceId,
            senderName = settings.displayName,
            createdAtMs = now,
            ttl = settings.defaultTtl.coerceIn(0, ProtocolConstants.MAX_TTL),
            priority = priority,
            category = category,
            peopleCount = safePeople,
            injuredCount = safeInjured,
            description = description.trim(),
            latitude = location?.lat,
            longitude = location?.lng,
            locationAccuracy = location?.acc,
            isMine = true,
            localStatus = LocalDeliveryStatus.QUEUED,
            ackStatus = AckStatus.NONE,
            cloudStatus = CloudSyncStatus.PENDING
        )

        sosDao.insertIgnore(entity)
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = id,
                direction = "CREATED",
                peerAddressOrName = settings.displayName,
                summary = "${category.name} SOS created (P$priority, $safePeople affected)"
            )
        )

        val wire = entity.toSosProtocolMessage()
        val sentPeers = activeBridge?.broadcast(wire) ?: 0
        if (sentPeers > 0) {
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.SENT)
            sosDao.insertEvent(
                PeerEventEntity(
                    messageId = id,
                    direction = "SENT",
                    peerAddressOrName = "$sentPeers Wi-Fi Direct peer(s)",
                    summary = "Broadcast SOS over TCP port 8888"
                )
            )
        }

        if (settings.autoCloudSyncEnabled) {
            enqueueSyncFn(appContext)
        }
        return sosDao.getById(id) ?: entity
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
                    AckStatus.NONE -> LocalDeliveryStatus.DELIVERED
                }

                val entity = SosEntity(
                    id = message.id,
                    protocolVersion = message.v,
                    messageType = MessageType.SOS,
                    originDeviceId = message.origin,
                    senderName = message.name,
                    createdAtMs = message.ts,
                    ttl = message.ttl,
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
                    cloudStatus = CloudSyncStatus.PENDING
                )

                val rowId = sosDao.insertIgnore(entity)
                if (rowId == -1L) {
                    // Already known -> duplicate suppression
                    return
                }

                _incomingSosAlerts.emit(entity)
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = "RECEIVED",
                        peerAddressOrName = message.name ?: fromIp,
                        summary = "Received ${category.name} SOS (P$prio)"
                    )
                )

                // Send lightweight HAVE confirmation back so sender marks DELIVERED
                val haveReceipt = ProtocolMessage(
                    type = MessageType.HAVE.name,
                    origin = settings.deviceId,
                    name = settings.displayName,
                    ttl = 0,
                    haveIds = listOf(message.id)
                )
                activeBridge?.sendToSocket(fromSocketId, haveReceipt)

                // Controlled forwarding with TTL decrement & excluding source socket
                if (settings.autoForwardEnabled) {
                    val forwarded = ProtocolCodec.decrementForForward(message)
                    if (forwarded != null) {
                        val fwdCount = activeBridge?.broadcast(
                            forwarded,
                            excludeSocketId = fromSocketId,
                            isForward = true
                        ) ?: 0
                        if (fwdCount > 0) {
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
                    sosDao.advanceLocalStatus(knownId, LocalDeliveryStatus.DELIVERED)
                }
            }

            else -> Unit
        }
    }

    suspend fun onPeerConfirmedIds(ids: List<String>) {
        ids.forEach { id ->
            sosDao.advanceLocalStatus(id, LocalDeliveryStatus.DELIVERED)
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
            val msg = "All local reports are already synced"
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

            // 1. Upload the canonical SOS payload
            val sosResult = cloudApiClient.uploadMessage(baseUrl, apiKey, entity.toSosProtocolMessage())
            when (sosResult) {
                is CloudCallResult.Success -> {
                    // 2. If locally acknowledged/resolved, also sync ACK state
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
                            status = CloudSyncStatus.SYNCED,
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
