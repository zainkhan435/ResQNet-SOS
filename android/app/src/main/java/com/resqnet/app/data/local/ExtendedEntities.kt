package com.resqnet.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    indices = [Index("conversationId"), Index("groupId"), Index("sentAtMs")]
)
data class ChatMessageEntity(
    @PrimaryKey
    val messageId: String,
    val channelType: String, // DIRECT | GROUP | CHECKIN
    val conversationId: String,
    val senderDeviceId: String,
    val senderName: String?,
    val recipientDeviceId: String?,
    val groupId: String?,
    val contentType: String, // TEXT | VOICE | IMAGE | LOCATION | SAFE_CHECKIN
    val textBody: String?,
    val mediaLocalPath: String? = null,
    val mediaId: String? = null,
    val mediaDurationSec: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val deliveryStatus: String = "QUEUED", // QUEUED | SENT | DELIVERED | READ
    val encrypted: Boolean = false,
    val isMine: Boolean = false,
    val sentAtMs: Long = System.currentTimeMillis(),
    val cloudSynced: Boolean = false
)

@Entity(tableName = "emergency_groups")
data class EmergencyGroupEntity(
    @PrimaryKey
    val groupId: String,
    val groupName: String,
    val createdByDeviceId: String,
    val memberIdsCsv: String,
    val lastMessagePreview: String = "",
    val lastActivityMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "media_transfers")
data class MediaTransferEntity(
    @PrimaryKey
    val mediaId: String,
    val parentMessageId: String,
    val mediaKind: String, // VOICE_NOTE | PHOTO
    val mimeType: String,
    val localPath: String,
    val sha256: String,
    val totalBytes: Long,
    val chunkSize: Int,
    val totalChunks: Int,
    val receivedChunksCsv: String = "",
    val durationSec: Int = 0,
    val status: String = "PENDING", // PENDING | TRANSFERRING | VERIFIED | FAILED
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "device_heartbeats")
data class DeviceHeartbeatEntity(
    @PrimaryKey
    val deviceId: String,
    val displayName: String,
    val senderTag: String,
    val rssi: Int? = null,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val accuracyMeters: Float? = null,
    val batteryPercent: Int? = null,
    val disasterModeActive: Boolean = false,
    val reachabilityStatus: String = "ONLINE", // ONLINE | OUT_OF_RANGE | MISSING_ALERT
    val safetyStatus: String = "UNKNOWN", // UNKNOWN | SAFE | SOS
    val lastSeenMs: Long = System.currentTimeMillis(),
    val lastCommsMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "emergency_cards")
data class EmergencyCardEntity(
    @PrimaryKey
    val deviceId: String,
    val bloodGroup: String = "",
    val medicalConditions: String = "",
    val emergencyContact: String = "",
    val specialAssistance: String = "",
    val preferredLanguage: String = "en",
    val shareConsent: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "location_history")
data class LocationHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val rowId: Long = 0,
    val deviceId: String,
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float? = null,
    val altitude: Double? = null,
    val isLastKnown: Boolean = false,
    val recordedAtMs: Long = System.currentTimeMillis()
)
