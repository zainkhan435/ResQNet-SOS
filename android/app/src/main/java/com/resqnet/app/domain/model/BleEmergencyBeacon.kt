package com.resqnet.app.domain.model

import java.security.MessageDigest

data class BleEmergencyBeacon(
    val version: Int = 1,
    val isEmergency: Boolean,
    val isRelayed: Boolean,
    val category: EmergencyCategory,
    val priority: Int,
    val ttl: Int,
    val beaconTagHex: String,
    val senderTag: String,
    val timestampMinuteLow16: Int
)

data class BleBeaconBroadcastSpec(
    val sosId: String,
    val category: EmergencyCategory,
    val priority: Int,
    val ttl: Int,
    val isRelayed: Boolean,
    val originDeviceId: String,
    val createdAtMs: Long
) {
    val beaconTagHex: String
        get() = BleEmergencyBeaconCodec.deriveBeaconTagHex(sosId)
}

data class BleEmergencyDetection(
    val beaconTagHex: String,
    val deviceAddress: String,
    val senderTag: String,
    val category: EmergencyCategory,
    val priority: Int,
    val ttl: Int,
    val isRelayed: Boolean,
    val rssi: Int,
    val detectedAtMs: Long,
    val matchedDeviceName: String? = null
)

/**
 * Compact 18-byte privacy-safe BLE Service Data payload for ResQNet (Service UUID 0xFE99).
 *
 * Legacy BLE ad packets have a strict 31-byte limit:
 *   Flags (3B) + 16-bit Service UUID (4B) + Service Data Header (4B) + Payload (18B) = 29B <= 31B.
 *
 * Privacy rule: Contains ONLY protocol magic/version, emergency flag, category, priority, TTL,
 * 8-byte SOS beacon hash, 2-byte sender tag hash, 2-byte minute counter, and 1-byte checksum.
 * Never exposes names, phone numbers, descriptions, or GPS coordinates in public BLE frames.
 */
object BleEmergencyBeaconCodec {
    const val PAYLOAD_SIZE = 18
    private const val MAGIC_0: Byte = 'R'.code.toByte()
    private const val MAGIC_1: Byte = 'Q'.code.toByte()
    private const val PROTOCOL_VERSION = 1

    fun deriveBeaconTagHex(sosId: String): String =
        sha256(sosId).take(8).joinToString("") { "%02x".format(it) }

    fun deriveSenderTag(originDeviceId: String): String {
        val digest = sha256(originDeviceId)
        return "RN-%02X%02X".format(digest[0], digest[1])
    }

    fun encodeEmergencyBeacon(spec: BleBeaconBroadcastSpec): ByteArray =
        encode(
            isEmergency = true,
            isRelayed = spec.isRelayed,
            category = spec.category,
            priority = spec.priority,
            ttl = spec.ttl,
            idSeed = spec.sosId,
            originSeed = spec.originDeviceId,
            tsMs = spec.createdAtMs
        )

    fun encodeStandbyPresence(deviceId: String, tsMs: Long = System.currentTimeMillis()): ByteArray =
        encode(
            isEmergency = false,
            isRelayed = false,
            category = EmergencyCategory.OTHER,
            priority = 1,
            ttl = 0,
            idSeed = deviceId,
            originSeed = deviceId,
            tsMs = tsMs
        )

    private fun encode(
        isEmergency: Boolean,
        isRelayed: Boolean,
        category: EmergencyCategory,
        priority: Int,
        ttl: Int,
        idSeed: String,
        originSeed: String,
        tsMs: Long
    ): ByteArray {
        val out = ByteArray(PAYLOAD_SIZE)
        out[0] = MAGIC_0
        out[1] = MAGIC_1

        val flags = (if (isEmergency) 0x01 else 0x00) or (if (isRelayed) 0x02 else 0x00)
        out[2] = (((PROTOCOL_VERSION and 0x0F) shl 4) or (flags and 0x0F)).toByte()

        val catOrd = category.ordinal.coerceIn(0, 15)
        val prio = priority.coerceIn(1, 5)
        out[3] = ((catOrd shl 4) or (prio and 0x0F)).toByte()
        out[4] = (ttl.coerceIn(0, 15) and 0x0F).toByte()

        val sosHash = sha256(idSeed)
        for (i in 0 until 8) {
            out[5 + i] = sosHash[i]
        }

        val originHash = sha256(originSeed)
        out[13] = originHash[0]
        out[14] = originHash[1]

        val minLow16 = ((tsMs / 60_000L).toInt() and 0xFFFF)
        out[15] = ((minLow16 ushr 8) and 0xFF).toByte()
        out[16] = (minLow16 and 0xFF).toByte()

        var xor = 0
        for (i in 0 until 17) {
            xor = xor xor (out[i].toInt() and 0xFF)
        }
        out[17] = (xor and 0xFF).toByte()
        return out
    }

    fun decode(bytes: ByteArray?): BleEmergencyBeacon? {
        if (bytes == null || bytes.size != PAYLOAD_SIZE) return null
        if (bytes[0] != MAGIC_0 || bytes[1] != MAGIC_1) return null

        var xor = 0
        for (i in 0 until 17) {
            xor = xor xor (bytes[i].toInt() and 0xFF)
        }
        if ((xor and 0xFF) != (bytes[17].toInt() and 0xFF)) return null

        val verFlags = bytes[2].toInt() and 0xFF
        val version = (verFlags ushr 4) and 0x0F
        if (version != PROTOCOL_VERSION) return null
        val isEmergency = (verFlags and 0x01) != 0
        val isRelayed = (verFlags and 0x02) != 0

        val catPrio = bytes[3].toInt() and 0xFF
        val catOrd = (catPrio ushr 4) and 0x0F
        val category = EmergencyCategory.entries.getOrNull(catOrd) ?: EmergencyCategory.OTHER
        val priority = (catPrio and 0x0F).coerceIn(1, 5)
        val ttl = bytes[4].toInt() and 0x0F

        val tagHex = (5 until 13).joinToString("") { "%02x".format(bytes[it]) }
        val senderTag = "RN-%02X%02X".format(bytes[13], bytes[14])
        val minuteLow16 = ((bytes[15].toInt() and 0xFF) shl 8) or (bytes[16].toInt() and 0xFF)

        return BleEmergencyBeacon(
            version = version,
            isEmergency = isEmergency,
            isRelayed = isRelayed,
            category = category,
            priority = priority,
            ttl = ttl,
            beaconTagHex = tagHex,
            senderTag = senderTag,
            timestampMinuteLow16 = minuteLow16
        )
    }

    private fun sha256(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
}
