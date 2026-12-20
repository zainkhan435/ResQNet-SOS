package com.resqnet.app.domain.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

object ProtocolConstants {
    const val PROTOCOL_VERSION = 1
    const val DEFAULT_TCP_PORT = 8888
    const val DEFAULT_TTL = 4
    const val MAX_TTL = 6
    const val DEFAULT_EXPIRATION_MS = 24L * 60L * 60L * 1000L
    const val MAX_NDJSON_BYTES = 65_536
}

enum class MessageType {
    SOS,
    ACK,
    HELLO,
    HAVE,
    WIFI_DIRECT_EMERGENCY,
    CHAT_DIRECT,
    CHAT_GROUP,
    SAFE_CHECKIN,
    HEARTBEAT,
    MISSING_ALERT,
    RESPONDER_CLAIM,
    MEDIA_HEADER,
    MEDIA_CHUNK,
    MEDIA_ACK;

    companion object {
        fun fromWire(value: String?): MessageType? = entries.firstOrNull { it.name == value }
    }
}

enum class NotificationLifecycleState {
    RECEIVED,
    DELIVERED,
    ACKNOWLEDGED,
    READ,
    RESPONDER_ACK,
    RESOLVED;

    companion object {
        fun fromString(value: String?): NotificationLifecycleState =
            entries.firstOrNull { it.name == value } ?: RECEIVED
    }
}

enum class EmergencyCategory(val label: String, val basePriority: Int) {
    MEDICAL("Medical", 4),
    ACCIDENT("Accident", 4),
    FIRE("Fire", 4),
    TRAPPED("Trapped", 5),
    OTHER("General Emergency", 2),
    SECURITY("Security Threat", 3),
    SUPPLIES("Food / Water / Supplies", 2);

    companion object {
        fun fromWire(value: String?): EmergencyCategory? = entries.firstOrNull { it.name == value }
        fun primaryFormCategories(): List<EmergencyCategory> =
            listOf(MEDICAL, ACCIDENT, FIRE, TRAPPED, OTHER)
    }
}

enum class AckStatus {
    NONE,
    RESPONDER_ACK,
    RESOLVED;

    companion object {
        fun fromWire(value: String?): AckStatus? = entries.firstOrNull { it.name == value }
    }
}

enum class LocalDeliveryStatus(val rank: Int, val displayLabel: String) {
    CREATED(0, "Saved Locally"),
    QUEUED(1, "Queued"),
    SENDING(2, "Sent"),
    DELIVERED_TO_PEER(3, "Delivered to Peer"),
    ACKNOWLEDGED(4, "Acknowledged"),
    RESOLVED(5, "Resolved");

    fun canAdvanceTo(next: LocalDeliveryStatus): Boolean = next.rank > this.rank
}

enum class CloudSyncStatus(val displayLabel: String) {
    PENDING("Pending AWS Sync"),
    SYNCING("Syncing to AWS..."),
    SYNCED_TO_AWS("Synced to AWS"),
    FAILED("AWS Sync Failed")
}

enum class UserRole(val displayName: String) {
    CITIZEN("Citizen"),
    RESPONDER("Responder");

    companion object {
        fun fromString(value: String?): UserRole =
            entries.firstOrNull { it.name == value } ?: CITIZEN
    }
}

@Serializable
data class GeoLocation(
    val lat: Double,
    val lng: Double,
    val acc: Float? = null,
    val alt: Double? = null,
    val recordedAtMs: Long? = null,
    val isLastKnown: Boolean? = null
)

@Serializable
data class ProtocolMessage(
    val v: Int = ProtocolConstants.PROTOCOL_VERSION,
    val id: String = UUID.randomUUID().toString(),
    val type: String,
    val origin: String,
    val name: String? = null,
    val ts: Long = System.currentTimeMillis(),
    val ttl: Int = ProtocolConstants.DEFAULT_TTL,
    val prio: Int? = null,
    val cat: String? = null,
    val people: Int? = null,
    val injured: Int? = null,
    val text: String? = null,
    val loc: GeoLocation? = null,
    val ref: String? = null,
    val ackStatus: String? = null,
    val haveIds: List<String>? = null,
    val expiresAt: Long? = null,
    val relayPath: List<String>? = null,
    val reachedDevices: List<String>? = null,
    val attachmentKey: String? = null,
    val voiceAttachmentKey: String? = null,
    // Extended messaging, disaster heartbeat, and resumable media fields (ignored cleanly by v1 peers)
    val recipientId: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val encryptedPayload: String? = null,
    val authTag: String? = null,
    val batteryPct: Int? = null,
    val disasterMode: Boolean? = null,
    val claimStatus: String? = null,
    val mediaId: String? = null,
    val mediaKind: String? = null,
    val mimeType: String? = null,
    val sha256: String? = null,
    val totalBytes: Long? = null,
    val durationSec: Int? = null,
    val chunkIndex: Int? = null,
    val totalChunks: Int? = null,
    val chunkDataB64: String? = null,
    val missingDeviceId: String? = null,
    // Authenticated ECDH/ECDSA key-exchange & replay protection (ignored cleanly by v1 peers)
    val senderPubKey: String? = null,
    val keyExchangeAlg: String? = null,
    val nonce: String? = null,
    val signature: String? = null
)

object SeverityCalculator {
    fun calculate(category: EmergencyCategory, people: Int, injured: Int): Int {
        var score = category.basePriority
        if (injured >= 1) score += 1
        if (people >= 5) score += 1
        return score.coerceIn(1, 5)
    }

    fun labelForPriority(prio: Int): String = when (prio.coerceIn(1, 5)) {
        5 -> "CRITICAL"
        4 -> "HIGH"
        3 -> "ELEVATED"
        2 -> "MODERATE"
        else -> "LOW"
    }
}

sealed class ValidationResult {
    data object Valid : ValidationResult()
    data class Invalid(val errors: List<String>) : ValidationResult()
}

object ProtocolCodec {
    @OptIn(ExperimentalSerializationApi::class)
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encodeNdjson(message: ProtocolMessage): String {
        val raw = json.encodeToString(message)
        return raw.replace("\r", " ").replace("\n", " ") + "\n"
    }

    fun encodeJson(message: ProtocolMessage): String = json.encodeToString(message)

    fun decodeLine(line: String): Result<ProtocolMessage> {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty message frame"))
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > ProtocolConstants.MAX_NDJSON_BYTES) {
            return Result.failure(IllegalArgumentException("Frame exceeds 64 KB safety limit"))
        }
        return runCatching {
            val parsed = json.decodeFromString<ProtocolMessage>(trimmed)
            when (val validation = validate(parsed)) {
                ValidationResult.Valid -> parsed
                is ValidationResult.Invalid ->
                    throw IllegalArgumentException(validation.errors.joinToString("; "))
            }
        }
    }

    fun validate(msg: ProtocolMessage): ValidationResult {
        val errors = mutableListOf<String>()
        if (msg.v != ProtocolConstants.PROTOCOL_VERSION) {
            errors += "Unsupported protocol version: ${msg.v}"
        }
        if (msg.id.isBlank() || msg.id.length > 64) {
            errors += "id must be 1..64 characters"
        }
        if (msg.origin.isBlank() || msg.origin.length > 64) {
            errors += "origin must be 1..64 characters"
        }
        if (msg.ts <= 0L) {
            errors += "ts must be positive"
        }
        if (msg.ttl < 0 || msg.ttl > ProtocolConstants.MAX_TTL) {
            errors += "ttl must be within 0..${ProtocolConstants.MAX_TTL}"
        }

        val parsedType = MessageType.fromWire(msg.type)
        if (parsedType == null) {
            errors += "Unknown message type: ${msg.type}"
            return ValidationResult.Invalid(errors)
        }

        when (parsedType) {
            MessageType.SOS -> {
                if (EmergencyCategory.fromWire(msg.cat) == null) {
                    errors += "Invalid SOS category: ${msg.cat}"
                }
                val people = msg.people ?: 1
                val injured = msg.injured ?: 0
                if (people !in 1..10_000) errors += "people must be 1..10000"
                if (injured !in 0..10_000) errors += "injured must be 0..10000"
                if (msg.text.isNullOrBlank() || msg.text.length > 1000) {
                    errors += "text must be non-blank and <= 1000 chars"
                }
                msg.loc?.let { loc ->
                    if (!loc.lat.isFinite() || loc.lat !in -90.0..90.0) {
                        errors += "loc.lat out of bounds"
                    }
                    if (!loc.lng.isFinite() || loc.lng !in -180.0..180.0) {
                        errors += "loc.lng out of bounds"
                    }
                }
            }

            MessageType.ACK -> {
                if (msg.ref.isNullOrBlank() || msg.ref.length > 64) {
                    errors += "ACK requires ref referencing SOS id"
                }
                val ack = AckStatus.fromWire(msg.ackStatus)
                if (ack != AckStatus.RESPONDER_ACK && ack != AckStatus.RESOLVED) {
                    errors += "ACK requires ackStatus RESPONDER_ACK or RESOLVED"
                }
            }

            MessageType.HELLO -> Unit

            MessageType.HAVE -> {
                val ids = msg.haveIds
                if (ids == null || ids.size > 200) {
                    errors += "HAVE requires haveIds list (max 200)"
                }
            }

            MessageType.WIFI_DIRECT_EMERGENCY -> {
                if (msg.text.isNullOrBlank() || msg.text.length > 2000) {
                    errors += "WIFI_DIRECT_EMERGENCY requires text (1..2000 chars)"
                }
            }

            MessageType.CHAT_DIRECT,
            MessageType.CHAT_GROUP -> {
                if (msg.text.isNullOrBlank() && msg.encryptedPayload.isNullOrBlank() && msg.mediaId.isNullOrBlank() && msg.loc == null) {
                    errors += "Chat frame must include text, encryptedPayload, mediaId, or location"
                }
            }

            MessageType.SAFE_CHECKIN,
            MessageType.HEARTBEAT,
            MessageType.MISSING_ALERT,
            MessageType.RESPONDER_CLAIM,
            MessageType.MEDIA_HEADER,
            MessageType.MEDIA_CHUNK,
            MessageType.MEDIA_ACK -> Unit
        }

        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }

    fun isExpired(msg: ProtocolMessage, nowMs: Long = System.currentTimeMillis()): Boolean {
        val exp = msg.expiresAt ?: return false
        return nowMs > exp
    }

    fun decrementForForward(
        msg: ProtocolMessage,
        relayNodeLabel: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): ProtocolMessage? {
        if (msg.ttl <= 0) return null
        if (isExpired(msg, nowMs)) return null
        val type = MessageType.fromWire(msg.type) ?: return null
        val relayable = setOf(
            MessageType.SOS,
            MessageType.ACK,
            MessageType.CHAT_DIRECT,
            MessageType.CHAT_GROUP,
            MessageType.SAFE_CHECKIN,
            MessageType.MISSING_ALERT,
            MessageType.RESPONDER_CLAIM,
            MessageType.MEDIA_HEADER,
            MessageType.MEDIA_CHUNK
        )
        if (type !in relayable) return null

        val currentPath = msg.relayPath.orEmpty()
        val nextPath = if (!relayNodeLabel.isNullOrBlank() && currentPath.lastOrNull() != relayNodeLabel) {
            (currentPath + relayNodeLabel).takeLast(16)
        } else {
            currentPath.ifEmpty { null }
        }
        return msg.copy(
            ttl = msg.ttl - 1,
            relayPath = nextPath
        )
    }
}
