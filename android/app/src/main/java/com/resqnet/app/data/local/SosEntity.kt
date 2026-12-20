package com.resqnet.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.NotificationLifecycleState
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage

@Entity(tableName = "sos_reports")
data class SosEntity(
    @PrimaryKey
    val id: String,
    val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val messageType: MessageType = MessageType.SOS,
    val originDeviceId: String,
    val senderName: String?,
    val createdAtMs: Long,
    val ttl: Int,
    val priority: Int,
    val category: EmergencyCategory,
    val peopleCount: Int,
    val injuredCount: Int,
    val description: String,
    val latitude: Double?,
    val longitude: Double?,
    val locationAccuracy: Float?,
    val isMine: Boolean,
    val localStatus: LocalDeliveryStatus,
    val ackStatus: AckStatus,
    val ackMessageId: String? = null,
    val ackBy: String? = null,
    val ackNote: String? = null,
    val ackAtMs: Long? = null,
    val cloudStatus: CloudSyncStatus = CloudSyncStatus.PENDING,
    val cloudError: String? = null,
    val cloudRetryCount: Int = 0,
    val lastCloudAttemptMs: Long? = null,
    val syncedAtMs: Long? = null,
    val hopCount: Int = 0,
    val forwardedFrom: String? = null,
    val forwardedToCount: Int = 0,
    val deliveredAtMs: Long? = null,
    val expiresAtMs: Long = createdAtMs + ProtocolConstants.DEFAULT_EXPIRATION_MS,
    val relayPathCsv: String = "",
    val reachedDevicesCsv: String = "",
    val forwardedThroughRelay: Boolean = false,
    val localAttachmentUri: String? = null,
    val s3AttachmentKey: String? = null,
    val beaconBroadcasted: Boolean = false,
    val detectedViaBle: Boolean = false,
    val notificationState: NotificationLifecycleState = NotificationLifecycleState.RECEIVED,
    val alertSilenced: Boolean = false,
    val voiceNoteUri: String? = null,
    val voiceNoteKey: String? = null,
    val voiceNoteDurationSec: Int = 0,
    val claimedByResponderId: String? = null,
    val claimedByResponderName: String? = null,
    val responderClaimStatus: String? = null,
    val locationAltitude: Double? = null
) {
    fun relayPathList(): List<String> =
        relayPathCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun reachedDevicesList(): List<String> =
        reachedDevicesCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs

    fun toSosProtocolMessage(): ProtocolMessage = ProtocolMessage(
        v = protocolVersion,
        id = id,
        type = MessageType.SOS.name,
        origin = originDeviceId,
        name = senderName,
        ts = createdAtMs,
        ttl = ttl,
        prio = priority,
        cat = category.name,
        people = peopleCount,
        injured = injuredCount,
        text = description,
        loc = if (latitude != null && longitude != null) {
            GeoLocation(latitude, longitude, locationAccuracy, locationAltitude)
        } else {
            null
        },
        ackStatus = if (ackStatus == AckStatus.NONE) null else ackStatus.name,
        expiresAt = expiresAtMs,
        relayPath = relayPathList().ifEmpty { listOfNotNull(senderName ?: originDeviceId) },
        reachedDevices = reachedDevicesList().ifEmpty { null },
        attachmentKey = s3AttachmentKey,
        voiceAttachmentKey = voiceNoteKey
    )

    fun toAckProtocolMessage(): ProtocolMessage? {
        if (ackStatus == AckStatus.NONE) return null
        return ProtocolMessage(
            v = protocolVersion,
            id = ackMessageId ?: "ack-$id-${ackStatus.name}",
            type = MessageType.ACK.name,
            origin = ackBy ?: originDeviceId,
            name = ackBy,
            ts = ackAtMs ?: System.currentTimeMillis(),
            ttl = ProtocolConstants.DEFAULT_TTL,
            ref = id,
            ackStatus = ackStatus.name,
            text = ackNote,
            expiresAt = expiresAtMs
        )
    }

    companion object {
        fun encodeCsv(items: List<String>): String =
            items.map { it.replace("|", "/").trim() }.filter { it.isNotEmpty() }.distinct().joinToString("|")
    }
}
