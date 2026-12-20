package com.resqnet.app.data.repository

import android.content.Context
import com.resqnet.app.data.local.ChatMessageEntity
import com.resqnet.app.data.local.DeviceHeartbeatEntity
import com.resqnet.app.data.local.EmergencyCardEntity
import com.resqnet.app.data.local.EmergencyGroupEntity
import com.resqnet.app.data.local.ExtendedDao
import com.resqnet.app.data.local.LocationHistoryEntity
import com.resqnet.app.data.local.MediaTransferEntity
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.local.SosDao
import com.resqnet.app.data.media.MediaCaptureAndTransferManager
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.security.OfflineSecurityManager
import java.io.File
import java.util.UUID

/**
 * Handles extended offline-first disaster features cleanly without bloating core SOS persistence:
 * - Encrypted 1-to-1 and Group offline messaging
 * - Resumable chunked Voice Note & Photograph P2P transfers (SHA-256 verified)
 * - "I AM SAFE" emergency check-ins
 * - Disaster Mode device heartbeats & missing-device detection (last-known GPS)
 * - Responder claim locking (anti-duplicate rescue dispatch)
 * - Emergency Info Card & Location History
 */
class ExtendedOfflineCoordinator(
    private val appContext: Context,
    private val sosDao: SosDao,
    private val extendedDao: ExtendedDao,
    private val mediaManager: MediaCaptureAndTransferManager,
    private val onInboundNormalMessage: suspend (ChatMessageEntity) -> Unit = {}
) {
    fun buildConversationId(deviceA: String, deviceB: String): String {
        val sorted = listOf(deviceA.trim(), deviceB.trim()).sorted()
        return "dm:${sorted[0]}:${sorted[1]}"
    }

    suspend fun createDirectTextOrMedia(
        senderId: String,
        senderName: String,
        recipientDeviceId: String,
        textBody: String?,
        voiceFilePath: String? = null,
        voiceDurationSec: Int = 0,
        photoUriOrPath: String? = null,
        location: GeoLocation? = null,
        ttl: Int = ProtocolConstants.DEFAULT_TTL,
        bridge: MeshTransportBridge?
    ): ChatMessageEntity {
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val convId = buildConversationId(senderId, recipientDeviceId)
        val ecdhSessionKey = OfflineSecurityManager.getPeerSessionKey(recipientDeviceId)
        val encrypted = textBody?.takeIf { it.isNotBlank() }?.let {
            if (ecdhSessionKey != null) {
                OfflineSecurityManager.encryptWithKey(it, ecdhSessionKey)
            } else {
                OfflineSecurityManager.encryptText(it, convId)
            }
        }
        val encAlgTag = if (ecdhSessionKey != null) OfflineSecurityManager.ALG_ECDH_P256 else "AES256-CONV"

        var localMediaPath: String? = null
        var mediaId: String? = null
        var mediaFrames: List<ProtocolMessage> = emptyList()
        var contentType = "TEXT"

        if (!voiceFilePath.isNullOrBlank()) {
            val file = File(voiceFilePath)
            if (file.exists()) {
                contentType = "VOICE"
                localMediaPath = file.absolutePath
                val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                    parentMessageId = msgId,
                    file = file,
                    mediaKind = "VOICE_NOTE",
                    mimeType = "audio/mp4",
                    durationSec = voiceDurationSec.coerceAtLeast(1),
                    originDeviceId = senderId,
                    displayName = senderName,
                    ttl = ttl
                )
                extendedDao.upsertMediaTransfer(transfer)
                mediaId = transfer.mediaId
                mediaFrames = frames
            }
        } else if (!photoUriOrPath.isNullOrBlank()) {
            val compressed = mediaManager.prepareCompressedPhoto(photoUriOrPath).getOrNull()
            if (compressed != null && compressed.exists()) {
                contentType = "IMAGE"
                localMediaPath = compressed.absolutePath
                val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                    parentMessageId = msgId,
                    file = compressed,
                    mediaKind = "PHOTO",
                    mimeType = "image/jpeg",
                    durationSec = 0,
                    originDeviceId = senderId,
                    displayName = senderName,
                    ttl = ttl
                )
                extendedDao.upsertMediaTransfer(transfer)
                mediaId = transfer.mediaId
                mediaFrames = frames
            }
        } else if (location != null && textBody.isNullOrBlank()) {
            contentType = "LOCATION"
        }

        val entity = ChatMessageEntity(
            messageId = msgId,
            channelType = "DIRECT",
            conversationId = convId,
            senderDeviceId = senderId,
            senderName = senderName,
            recipientDeviceId = recipientDeviceId,
            groupId = null,
            contentType = contentType,
            textBody = textBody,
            mediaLocalPath = localMediaPath,
            mediaId = mediaId,
            mediaDurationSec = voiceDurationSec,
            latitude = location?.lat,
            longitude = location?.lng,
            accuracyMeters = location?.acc,
            deliveryStatus = "QUEUED",
            encrypted = encrypted != null,
            isMine = true,
            sentAtMs = now
        )
        extendedDao.insertMessageIgnore(entity)

        val authSeed = convId
        val wireText = encrypted ?: ""
        val wireMsg = ProtocolMessage(
            id = msgId,
            type = MessageType.CHAT_DIRECT.name,
            origin = senderId,
            name = senderName,
            ts = now,
            ttl = ttl,
            recipientId = recipientDeviceId,
            text = if (encrypted != null) "[Encrypted Message]" else textBody,
            encryptedPayload = encrypted,
            authTag = if (ecdhSessionKey != null) {
                encAlgTag
            } else {
                OfflineSecurityManager.signFrame("$msgId|$senderId|$recipientDeviceId|$wireText", authSeed)
            },
            mediaId = mediaId,
            mediaKind = if (contentType == "VOICE") "VOICE_NOTE" else if (contentType == "IMAGE") "PHOTO" else null,
            durationSec = voiceDurationSec,
            loc = location,
            relayPath = listOf(senderName),
            nonce = OfflineSecurityManager.randomNonceB64()
        )

        val sent = bridge?.broadcast(wireMsg) ?: 0
        mediaFrames.forEach { frame -> bridge?.broadcast(frame) }
        if (sent > 0) {
            extendedDao.updateChatDeliveryStatus(msgId, "SENT")
        }
        return entity.copy(deliveryStatus = if (sent > 0) "SENT" else "QUEUED")
    }

    /**
     * Mode B: Wi-Fi Direct Emergency Message — strictly separated from BLE SOS beacons
     * and emergency alarm vibration. Sends direct/TCP emergency text over Wi-Fi Direct only.
     */
    suspend fun sendWifiDirectEmergency(
        senderId: String,
        senderName: String,
        recipientDeviceId: String?,
        textBody: String,
        location: GeoLocation? = null,
        bridge: MeshTransportBridge?
    ): ChatMessageEntity {
        val msgId = "wde-${UUID.randomUUID().toString().take(12)}"
        val now = System.currentTimeMillis()
        val targetPeer = recipientDeviceId?.trim()?.takeIf { it.isNotEmpty() }
        val convId = if (targetPeer != null) "wde:${buildConversationId(senderId, targetPeer)}" else "wde:broadcast"
        val cleanText = textBody.trim()

        val entity = ChatMessageEntity(
            messageId = msgId,
            channelType = "WIFI_DIRECT_EMERGENCY",
            conversationId = convId,
            senderDeviceId = senderId,
            senderName = senderName,
            recipientDeviceId = targetPeer,
            groupId = null,
            contentType = "TEXT",
            textBody = cleanText,
            latitude = location?.lat,
            longitude = location?.lng,
            accuracyMeters = location?.acc,
            deliveryStatus = "QUEUED",
            encrypted = false,
            isMine = true,
            sentAtMs = now
        )
        extendedDao.insertMessageIgnore(entity)

        val wireMsg = ProtocolMessage(
            id = msgId,
            type = MessageType.WIFI_DIRECT_EMERGENCY.name,
            origin = senderId,
            name = senderName,
            ts = now,
            ttl = 1, // direct Wi-Fi Direct delivery only, never BLE beacon or wide mesh flood
            recipientId = targetPeer,
            text = cleanText,
            loc = location,
            relayPath = listOf(senderName),
            nonce = OfflineSecurityManager.randomNonceB64()
        )
        val sent = bridge?.broadcast(wireMsg) ?: 0
        if (sent > 0) {
            extendedDao.updateChatDeliveryStatus(msgId, "SENT")
        }
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = msgId,
                direction = "WIFI_DIRECT_EMERGENCY",
                peerAddressOrName = targetPeer ?: "Wi-Fi Direct Peers",
                summary = "Sent Wi-Fi Direct emergency text (no BLE beacon)"
            )
        )
        return entity.copy(deliveryStatus = if (sent > 0) "SENT" else "QUEUED")
    }

    suspend fun createOrUpdateGroup(
        groupId: String,
        groupName: String,
        creatorId: String,
        members: List<String>
    ): EmergencyGroupEntity {
        val cleanMembers = (members + creatorId).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val group = EmergencyGroupEntity(
            groupId = groupId.ifBlank { "grp-${UUID.randomUUID().toString().take(8)}" },
            groupName = groupName.trim().ifBlank { "Emergency Group" },
            createdByDeviceId = creatorId,
            memberIdsCsv = cleanMembers.joinToString(","),
            lastMessagePreview = "Group active (${cleanMembers.size} member(s))",
            lastActivityMs = System.currentTimeMillis()
        )
        extendedDao.upsertGroup(group)
        return group
    }

    suspend fun sendGroupMessage(
        senderId: String,
        senderName: String,
        groupId: String,
        groupName: String,
        textBody: String?,
        voiceFilePath: String? = null,
        voiceDurationSec: Int = 0,
        photoUriOrPath: String? = null,
        location: GeoLocation? = null,
        ttl: Int = ProtocolConstants.DEFAULT_TTL,
        bridge: MeshTransportBridge?
    ): ChatMessageEntity {
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val encrypted = textBody?.takeIf { it.isNotBlank() }?.let {
            OfflineSecurityManager.encryptText(it, groupId)
        }
        var contentType = if (location != null && textBody.isNullOrBlank()) "LOCATION" else "TEXT"
        var localMediaPath: String? = null
        var mediaId: String? = null
        var mediaFrames: List<ProtocolMessage> = emptyList()

        if (!voiceFilePath.isNullOrBlank() && File(voiceFilePath).exists()) {
            contentType = "VOICE"
            val file = File(voiceFilePath)
            localMediaPath = file.absolutePath
            val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                msgId, file, "VOICE_NOTE", "audio/mp4", voiceDurationSec.coerceAtLeast(1), senderId, senderName, ttl
            )
            extendedDao.upsertMediaTransfer(transfer)
            mediaId = transfer.mediaId
            mediaFrames = frames
        } else if (!photoUriOrPath.isNullOrBlank()) {
            val file = mediaManager.prepareCompressedPhoto(photoUriOrPath).getOrNull()
            if (file != null && file.exists()) {
                contentType = "IMAGE"
                localMediaPath = file.absolutePath
                val (transfer, frames) = mediaManager.buildMediaTransferFrames(
                    msgId, file, "PHOTO", "image/jpeg", 0, senderId, senderName, ttl
                )
                extendedDao.upsertMediaTransfer(transfer)
                mediaId = transfer.mediaId
                mediaFrames = frames
            }
        }

        val entity = ChatMessageEntity(
            messageId = msgId,
            channelType = "GROUP",
            conversationId = groupId,
            senderDeviceId = senderId,
            senderName = senderName,
            recipientDeviceId = null,
            groupId = groupId,
            contentType = contentType,
            textBody = textBody,
            mediaLocalPath = localMediaPath,
            mediaId = mediaId,
            mediaDurationSec = voiceDurationSec,
            latitude = location?.lat,
            longitude = location?.lng,
            accuracyMeters = location?.acc,
            deliveryStatus = "QUEUED",
            encrypted = encrypted != null,
            isMine = true,
            sentAtMs = now
        )
        extendedDao.insertMessageIgnore(entity)
        createOrUpdateGroup(groupId, groupName, senderId, listOf(senderId))

        val wire = ProtocolMessage(
            id = msgId,
            type = MessageType.CHAT_GROUP.name,
            origin = senderId,
            name = senderName,
            ts = now,
            ttl = ttl,
            groupId = groupId,
            groupName = groupName,
            text = if (encrypted != null) "[Encrypted Group Message]" else textBody,
            encryptedPayload = encrypted,
            authTag = OfflineSecurityManager.signFrame("$msgId|$senderId|$groupId", groupId),
            mediaId = mediaId,
            mediaKind = if (contentType == "VOICE") "VOICE_NOTE" else if (contentType == "IMAGE") "PHOTO" else null,
            durationSec = voiceDurationSec,
            loc = location,
            relayPath = listOf(senderName),
            nonce = OfflineSecurityManager.randomNonceB64()
        )
        val sent = bridge?.broadcast(wire) ?: 0
        mediaFrames.forEach { bridge?.broadcast(it) }
        if (sent > 0) extendedDao.updateChatDeliveryStatus(msgId, "SENT")
        return entity
    }

    suspend fun sendSafeCheckIn(
        deviceId: String,
        displayName: String,
        note: String,
        location: GeoLocation?,
        bridge: MeshTransportBridge?
    ): ChatMessageEntity {
        val msgId = "safe-${UUID.randomUUID().toString().take(12)}"
        val now = System.currentTimeMillis()
        val cleanNote = note.trim().ifBlank { "I AM SAFE" }
        val entity = ChatMessageEntity(
            messageId = msgId,
            channelType = "CHECKIN",
            conversationId = "safety-checkin",
            senderDeviceId = deviceId,
            senderName = displayName,
            recipientDeviceId = null,
            groupId = null,
            contentType = "SAFE_CHECKIN",
            textBody = cleanNote,
            latitude = location?.lat,
            longitude = location?.lng,
            accuracyMeters = location?.acc,
            deliveryStatus = "QUEUED",
            isMine = true,
            sentAtMs = now
        )
        extendedDao.insertMessageIgnore(entity)
        val wire = ProtocolMessage(
            id = msgId,
            type = MessageType.SAFE_CHECKIN.name,
            origin = deviceId,
            name = displayName,
            ts = now,
            ttl = ProtocolConstants.DEFAULT_TTL,
            text = cleanNote,
            loc = location,
            relayPath = listOf(displayName)
        )
        val sent = bridge?.broadcast(wire) ?: 0
        if (sent > 0) extendedDao.updateChatDeliveryStatus(msgId, "SENT")
        sosDao.insertEvent(
            PeerEventEntity(
                messageId = msgId,
                direction = "SAFE_CHECKIN",
                peerAddressOrName = displayName,
                summary = "Sent I AM SAFE check-in ($cleanNote)"
            )
        )
        return entity
    }

    /**
     * Checks previously monitored devices during Disaster Mode.
     * Distinguishes brief connectivity drops (90s OUT_OF_RANGE) from prolonged disappearance (150s MISSING_ALERT)
     * and uses only the last-known received GPS + battery before disconnect.
     */
    suspend fun evaluateMissingDevicesAndEmitAlerts(
        ownDeviceId: String,
        ownName: String,
        disasterModeActive: Boolean,
        bridge: MeshTransportBridge?
    ): List<DeviceHeartbeatEntity> {
        if (!disasterModeActive) return emptyList()
        val now = System.currentTimeMillis()
        val alerts = mutableListOf<DeviceHeartbeatEntity>()
        for (hb in extendedDao.getAllHeartbeats()) {
            if (hb.deviceId == ownDeviceId) continue
            val elapsedMs = now - hb.lastSeenMs
            if (elapsedMs > MISSING_ALERT_THRESHOLD_MS && hb.reachabilityStatus != "MISSING_ALERT") {
                extendedDao.updateHeartbeatStatus(hb.deviceId, "MISSING_ALERT")
                val updated = hb.copy(reachabilityStatus = "MISSING_ALERT")
                alerts += updated

                val alertId = "miss-${hb.deviceId}-${hb.lastSeenMs / 60_000L}"
                val loc = if (hb.lastLat != null && hb.lastLng != null) {
                    GeoLocation(
                        lat = hb.lastLat,
                        lng = hb.lastLng,
                        acc = hb.accuracyMeters,
                        recordedAtMs = hb.lastSeenMs,
                        isLastKnown = true
                    )
                } else null
                val alertMsg = ProtocolMessage(
                    id = alertId,
                    type = MessageType.MISSING_ALERT.name,
                    origin = ownDeviceId,
                    name = ownName,
                    ts = now,
                    ttl = ProtocolConstants.DEFAULT_TTL,
                    missingDeviceId = hb.deviceId,
                    text = "Previously detected ResQNet device ${hb.displayName} is no longer reachable. Last-known battery: ${hb.batteryPercent ?: -1}%.",
                    loc = loc,
                    batteryPct = hb.batteryPercent,
                    relayPath = listOf(ownName)
                )
                bridge?.broadcast(alertMsg)
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = alertId,
                        direction = "MISSING_ALERT",
                        peerAddressOrName = hb.displayName,
                        summary = "Missing device alert — last seen ${(elapsedMs / 1000L)}s ago"
                    )
                )
            } else if (elapsedMs in OUT_OF_RANGE_THRESHOLD_MS..MISSING_ALERT_THRESHOLD_MS && hb.reachabilityStatus == "ONLINE") {
                extendedDao.updateHeartbeatStatus(hb.deviceId, "OUT_OF_RANGE")
            }
        }
        return alerts
    }

    suspend fun handleExtendedInbound(
        message: ProtocolMessage,
        ownDeviceId: String,
        ownName: String,
        fromSocketId: String,
        autoForward: Boolean,
        bridge: MeshTransportBridge?
    ): Boolean {
        val type = MessageType.fromWire(message.type) ?: return false
        when (type) {
            MessageType.WIFI_DIRECT_EMERGENCY -> {
                if (!message.nonce.isNullOrBlank() &&
                    !OfflineSecurityManager.validateNotReplay(message.nonce, message.ts)
                ) {
                    return true
                }
                val convId = if (!message.recipientId.isNullOrBlank()) {
                    "wde:${buildConversationId(message.origin, ownDeviceId)}"
                } else {
                    "wde:broadcast"
                }
                val entity = ChatMessageEntity(
                    messageId = message.id,
                    channelType = "WIFI_DIRECT_EMERGENCY",
                    conversationId = convId,
                    senderDeviceId = message.origin,
                    senderName = message.name,
                    recipientDeviceId = message.recipientId ?: ownDeviceId,
                    groupId = null,
                    contentType = "TEXT",
                    textBody = message.text ?: "Wi-Fi Direct Emergency Message",
                    latitude = message.loc?.lat,
                    longitude = message.loc?.lng,
                    accuracyMeters = message.loc?.acc,
                    deliveryStatus = "DELIVERED",
                    encrypted = false,
                    isMine = false,
                    sentAtMs = message.ts
                )
                val inserted = extendedDao.insertMessageIgnore(entity)
                if (inserted != -1L) {
                    // Send delivery confirmation over TCP without BLE beacon or SOS alarm
                    bridge?.sendToSocket(
                        fromSocketId,
                        ProtocolMessage(
                            id = "wde-ack-${message.id}",
                            type = MessageType.HAVE.name,
                            origin = ownDeviceId,
                            name = ownName,
                            ttl = 0,
                            haveIds = listOf(message.id)
                        )
                    )
                    onInboundNormalMessage(entity)
                }
                return true
            }

            MessageType.CHAT_DIRECT -> {
                if (!message.nonce.isNullOrBlank() &&
                    !OfflineSecurityManager.validateNotReplay(message.nonce, message.ts)
                ) {
                    return true
                }
                if (message.recipientId != null && message.recipientId != ownDeviceId) {
                    if (autoForward) {
                        ProtocolCodec.decrementForForward(message, ownName)?.let { fwd ->
                            bridge?.broadcast(fwd, excludeSocketId = fromSocketId, isForward = true)
                        }
                    }
                    return true
                }
                val convId = buildConversationId(message.origin, ownDeviceId)
                val peerKey = if (message.authTag == OfflineSecurityManager.ALG_ECDH_P256) {
                    OfflineSecurityManager.getPeerSessionKey(message.origin)
                } else null
                val decrypted = message.encryptedPayload?.let { payload ->
                    if (peerKey != null) {
                        OfflineSecurityManager.decryptWithKey(payload, peerKey)
                    } else null
                } ?: message.encryptedPayload?.let { OfflineSecurityManager.decryptText(it, convId) }
                val contentType = when {
                    message.mediaKind == "VOICE_NOTE" -> "VOICE"
                    message.mediaKind == "PHOTO" -> "IMAGE"
                    message.loc != null && message.encryptedPayload == null -> "LOCATION"
                    else -> "TEXT"
                }
                val chatEntity = ChatMessageEntity(
                    messageId = message.id,
                    channelType = "DIRECT",
                    conversationId = convId,
                    senderDeviceId = message.origin,
                    senderName = message.name,
                    recipientDeviceId = ownDeviceId,
                    groupId = null,
                    contentType = contentType,
                    textBody = decrypted ?: message.text,
                    mediaId = message.mediaId,
                    mediaDurationSec = message.durationSec ?: 0,
                    latitude = message.loc?.lat,
                    longitude = message.loc?.lng,
                    accuracyMeters = message.loc?.acc,
                    deliveryStatus = "DELIVERED",
                    encrypted = message.encryptedPayload != null,
                    isMine = false,
                    sentAtMs = message.ts
                )
                val inserted = extendedDao.insertMessageIgnore(chatEntity)
                if (inserted != -1L) {
                    onInboundNormalMessage(chatEntity)
                }
                return inserted != -1L
            }

            MessageType.CHAT_GROUP -> {
                val grpId = message.groupId ?: "default-group"
                val decrypted = message.encryptedPayload?.let { OfflineSecurityManager.decryptText(it, grpId) }
                val contentType = when {
                    message.mediaKind == "VOICE_NOTE" -> "VOICE"
                    message.mediaKind == "PHOTO" -> "IMAGE"
                    message.loc != null && message.encryptedPayload == null -> "LOCATION"
                    else -> "TEXT"
                }
                createOrUpdateGroup(grpId, message.groupName ?: "Emergency Group", message.origin, listOf(ownDeviceId, message.origin))
                val grpEntity = ChatMessageEntity(
                    messageId = message.id,
                    channelType = "GROUP",
                    conversationId = grpId,
                    senderDeviceId = message.origin,
                    senderName = message.name,
                    recipientDeviceId = null,
                    groupId = grpId,
                    contentType = contentType,
                    textBody = decrypted ?: message.text,
                    mediaId = message.mediaId,
                    mediaDurationSec = message.durationSec ?: 0,
                    latitude = message.loc?.lat,
                    longitude = message.loc?.lng,
                    accuracyMeters = message.loc?.acc,
                    deliveryStatus = "DELIVERED",
                    encrypted = message.encryptedPayload != null,
                    isMine = false,
                    sentAtMs = message.ts
                )
                val inserted = extendedDao.insertMessageIgnore(grpEntity)
                if (inserted != -1L) {
                    onInboundNormalMessage(grpEntity)
                }
                if (inserted != -1L && autoForward) {
                    ProtocolCodec.decrementForForward(message, ownName)?.let { fwd ->
                        bridge?.broadcast(fwd, excludeSocketId = fromSocketId, isForward = true)
                    }
                }
                return true
            }

            MessageType.SAFE_CHECKIN -> {
                val inserted = extendedDao.insertMessageIgnore(
                    ChatMessageEntity(
                        messageId = message.id,
                        channelType = "CHECKIN",
                        conversationId = "safety-checkin",
                        senderDeviceId = message.origin,
                        senderName = message.name,
                        recipientDeviceId = null,
                        groupId = null,
                        contentType = "SAFE_CHECKIN",
                        textBody = message.text ?: "I AM SAFE",
                        latitude = message.loc?.lat,
                        longitude = message.loc?.lng,
                        accuracyMeters = message.loc?.acc,
                        deliveryStatus = "DELIVERED",
                        isMine = false,
                        sentAtMs = message.ts
                    )
                )
                if (inserted != -1L && autoForward) {
                    ProtocolCodec.decrementForForward(message, ownName)?.let { fwd ->
                        bridge?.broadcast(fwd, excludeSocketId = fromSocketId, isForward = true)
                    }
                }
                return true
            }

            MessageType.HEARTBEAT -> {
                extendedDao.upsertHeartbeat(
                    DeviceHeartbeatEntity(
                        deviceId = message.origin,
                        displayName = message.name ?: message.origin,
                        senderTag = message.origin.take(10),
                        lastLat = message.loc?.lat,
                        lastLng = message.loc?.lng,
                        accuracyMeters = message.loc?.acc,
                        batteryPercent = message.batteryPct,
                        disasterModeActive = message.disasterMode == true,
                        reachabilityStatus = "ONLINE",
                        lastSeenMs = System.currentTimeMillis(),
                        lastCommsMs = System.currentTimeMillis()
                    )
                )
                return true
            }

            MessageType.MISSING_ALERT -> {
                val missingId = message.missingDeviceId ?: message.origin
                extendedDao.updateHeartbeatStatus(missingId, "MISSING_ALERT")
                sosDao.insertEvent(
                    PeerEventEntity(
                        messageId = message.id,
                        direction = "MISSING_ALERT",
                        peerAddressOrName = message.name ?: missingId,
                        summary = message.text ?: "Missing device alert received"
                    )
                )
                if (autoForward) {
                    ProtocolCodec.decrementForForward(message, ownName)?.let { fwd ->
                        bridge?.broadcast(fwd, excludeSocketId = fromSocketId, isForward = true)
                    }
                }
                return true
            }

            MessageType.RESPONDER_CLAIM -> {
                val sosId = message.ref ?: return true
                sosDao.updateResponderClaim(
                    id = sosId,
                    respId = message.origin,
                    respName = message.name ?: message.origin,
                    status = message.claimStatus ?: "ASSIGNED"
                )
                if (autoForward) {
                    ProtocolCodec.decrementForForward(message, ownName)?.let { fwd ->
                        bridge?.broadcast(fwd, excludeSocketId = fromSocketId, isForward = true)
                    }
                }
                return true
            }

            MessageType.MEDIA_HEADER -> {
                val mediaId = message.mediaId ?: return true
                val existing = extendedDao.getMediaTransfer(mediaId)
                if (existing == null) {
                    extendedDao.upsertMediaTransfer(
                        MediaTransferEntity(
                            mediaId = mediaId,
                            parentMessageId = message.ref ?: mediaId,
                            mediaKind = message.mediaKind ?: "PHOTO",
                            mimeType = message.mimeType ?: "image/jpeg",
                            localPath = "",
                            sha256 = message.sha256 ?: "",
                            totalBytes = message.totalBytes ?: 0L,
                            chunkSize = MediaCaptureAndTransferManager.CHUNK_SIZE_BYTES,
                            totalChunks = message.totalChunks ?: 1,
                            durationSec = message.durationSec ?: 0,
                            status = "TRANSFERRING"
                        )
                    )
                } else if (existing.status == "VERIFIED") {
                    bridge?.sendToSocket(
                        fromSocketId,
                        ProtocolMessage(
                            id = "mack-$mediaId",
                            type = MessageType.MEDIA_ACK.name,
                            origin = ownDeviceId,
                            name = ownName,
                            ttl = 0,
                            ref = existing.parentMessageId,
                            mediaId = mediaId,
                            text = "VERIFIED:${existing.sha256.take(12)}"
                        )
                    )
                } else {
                    val missing = mediaManager.missingChunkIndices(existing)
                    if (missing.isNotEmpty()) {
                        bridge?.sendToSocket(
                            fromSocketId,
                            ProtocolMessage(
                                id = "mack-miss-$mediaId-${missing.size}",
                                type = MessageType.MEDIA_ACK.name,
                                origin = ownDeviceId,
                                name = ownName,
                                ttl = 0,
                                ref = existing.parentMessageId,
                                mediaId = mediaId,
                                text = "MISSING:${missing.joinToString(",")}"
                            )
                        )
                    }
                }
                return true
            }

            MessageType.MEDIA_CHUNK -> {
                val mediaId = message.mediaId ?: return true
                val header = extendedDao.getMediaTransfer(mediaId) ?: return true
                val chunkIndex = message.chunkIndex ?: return true
                val dataB64 = message.chunkDataB64 ?: return true
                val alreadyHave = header.receivedChunksCsv
                    .split(",")
                    .mapNotNull { it.trim().toIntOrNull() }
                    .contains(chunkIndex)
                if (header.status == "VERIFIED" || alreadyHave) {
                    return true
                }
                val updated = mediaManager.storeChunkAndTryAssemble(header, chunkIndex, dataB64)
                extendedDao.upsertMediaTransfer(updated)
                if (updated.status == "VERIFIED") {
                    extendedDao.updateChatDeliveryStatus(updated.parentMessageId, "DELIVERED")
                    bridge?.sendToSocket(
                        fromSocketId,
                        ProtocolMessage(
                            id = "mack-$mediaId",
                            type = MessageType.MEDIA_ACK.name,
                            origin = ownDeviceId,
                            name = ownName,
                            ttl = 0,
                            ref = updated.parentMessageId,
                            mediaId = mediaId,
                            text = "VERIFIED:${updated.sha256.take(12)}"
                        )
                    )
                }
                return true
            }

            MessageType.MEDIA_ACK -> {
                val mediaId = message.mediaId ?: return true
                val local = extendedDao.getMediaTransfer(mediaId) ?: return true
                val note = message.text.orEmpty()
                if (note.startsWith("VERIFIED:")) {
                    extendedDao.updateChatDeliveryStatus(local.parentMessageId, "DELIVERED")
                    extendedDao.upsertMediaTransfer(local.copy(status = "VERIFIED", updatedAtMs = System.currentTimeMillis()))
                } else if (note.startsWith("MISSING:") && local.localPath.isNotBlank()) {
                    val missing = note.removePrefix("MISSING:")
                        .split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                    val resumeFrames = mediaManager.buildMissingChunkFrames(
                        header = local,
                        missingIndices = missing,
                        originDeviceId = ownDeviceId,
                        displayName = ownName
                    )
                    resumeFrames.forEach { f -> bridge?.sendToSocket(fromSocketId, f) }
                }
                return true
            }

            else -> return false
        }
    }

    suspend fun retryPendingChatsAndMedia(
        ownDeviceId: String,
        ownName: String,
        bridge: MeshTransportBridge?
    ): Int {
        if (bridge == null) return 0
        var retried = 0
        val pendingChats = extendedDao.getPendingOutboundChats()
        for (chat in pendingChats) {
            val type = when (chat.channelType) {
                "WIFI_DIRECT_EMERGENCY" -> MessageType.WIFI_DIRECT_EMERGENCY.name
                "GROUP" -> MessageType.CHAT_GROUP.name
                "CHECKIN" -> MessageType.SAFE_CHECKIN.name
                else -> MessageType.CHAT_DIRECT.name
            }
            val encrypted = chat.textBody?.takeIf { chat.encrypted && it.isNotBlank() }?.let {
                OfflineSecurityManager.encryptText(it, chat.conversationId)
            }
            val msg = ProtocolMessage(
                id = chat.messageId,
                type = type,
                origin = ownDeviceId,
                name = ownName,
                ts = chat.sentAtMs,
                ttl = ProtocolConstants.DEFAULT_TTL,
                recipientId = chat.recipientDeviceId,
                groupId = chat.groupId,
                text = if (encrypted == null) chat.textBody else null,
                encryptedPayload = encrypted,
                mediaId = chat.mediaId,
                mediaKind = when (chat.contentType) {
                    "VOICE" -> "VOICE_NOTE"
                    "IMAGE" -> "PHOTO"
                    else -> null
                },
                durationSec = chat.mediaDurationSec.takeIf { it > 0 },
                loc = if (chat.latitude != null && chat.longitude != null) {
                    GeoLocation(chat.latitude, chat.longitude, chat.accuracyMeters ?: 50f)
                } else null
            )
            val sent = bridge.broadcast(msg)
            if (sent > 0) {
                retried++
                extendedDao.updateChatDeliveryStatus(chat.messageId, "SENT")
            }
        }

        val pendingMedia = extendedDao.getPendingMediaTransfers()
        for (transfer in pendingMedia) {
            if (transfer.localPath.isBlank()) continue
            val file = File(transfer.localPath)
            if (!file.exists()) continue
            val header = ProtocolMessage(
                id = "mh-${transfer.mediaId}",
                type = MessageType.MEDIA_HEADER.name,
                origin = ownDeviceId,
                name = ownName,
                ttl = ProtocolConstants.DEFAULT_TTL,
                ref = transfer.parentMessageId,
                mediaId = transfer.mediaId,
                mediaKind = transfer.mediaKind,
                mimeType = transfer.mimeType,
                sha256 = transfer.sha256,
                totalBytes = transfer.totalBytes,
                totalChunks = transfer.totalChunks,
                durationSec = transfer.durationSec
            )
            if (bridge.broadcast(header) > 0) {
                retried++
                val missing = mediaManager.missingChunkIndices(transfer)
                val frames = mediaManager.buildMissingChunkFrames(
                    header = transfer,
                    missingIndices = missing,
                    originDeviceId = ownDeviceId,
                    displayName = ownName
                )
                frames.forEach { f -> bridge.broadcast(f) }
            }
        }
        return retried
    }

    companion object {
        const val OUT_OF_RANGE_THRESHOLD_MS = 90_000L
        const val MISSING_ALERT_THRESHOLD_MS = 150_000L
    }
}
