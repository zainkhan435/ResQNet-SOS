package com.resqnet.app

import com.resqnet.app.domain.model.BleBeaconBroadcastSpec
import com.resqnet.app.domain.model.BleEmergencyBeaconCodec
import com.resqnet.app.domain.model.EmergencyCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleEmergencyBeaconTest {

    @Test
    fun `BLE emergency beacon fits within legacy 31-byte limit and round-trips cleanly`() {
        val spec = BleBeaconBroadcastSpec(
            sosId = "sos-uuid-12345678-90ab",
            category = EmergencyCategory.TRAPPED,
            priority = 5,
            ttl = 4,
            isRelayed = true,
            originDeviceId = "dev-a1b2c3d4",
            createdAtMs = 1_796_848_000_000L
        )

        val encoded = BleEmergencyBeaconCodec.encodeEmergencyBeacon(spec)
        assertEquals(BleEmergencyBeaconCodec.PAYLOAD_SIZE, encoded.size)

        // Flags(3B) + 16-bit ServiceUUID(4B) + ServiceDataHeader(4B) + payload(18B) = 29B <= 31B
        val totalLegacyPacketBytes = 3 + 4 + 4 + encoded.size
        assertTrue("BLE packet $totalLegacyPacketBytes exceeds 31B", totalLegacyPacketBytes <= 31)

        val decoded = BleEmergencyBeaconCodec.decode(encoded)
        assertNotNull(decoded)
        assertTrue(decoded!!.isEmergency)
        assertTrue(decoded.isRelayed)
        assertEquals(1, decoded.version)
        assertEquals(EmergencyCategory.TRAPPED, decoded.category)
        assertEquals(5, decoded.priority)
        assertEquals(4, decoded.ttl)
        assertEquals(BleEmergencyBeaconCodec.deriveBeaconTagHex(spec.sosId), decoded.beaconTagHex)
        assertEquals(BleEmergencyBeaconCodec.deriveSenderTag(spec.originDeviceId), decoded.senderTag)
    }

    @Test
    fun `BLE beacon does not expose plain device ID, free text, or coordinates`() {
        val spec = BleBeaconBroadcastSpec(
            sosId = "private-sos-id",
            category = EmergencyCategory.MEDICAL,
            priority = 4,
            ttl = 3,
            isRelayed = false,
            originDeviceId = "Alice-Galaxy-S24",
            createdAtMs = System.currentTimeMillis()
        )
        val encodedString = String(BleEmergencyBeaconCodec.encodeEmergencyBeacon(spec), Charsets.ISO_8859_1)
        assertFalse(encodedString.contains("Alice"))
        assertFalse(encodedString.contains("Galaxy"))
        assertFalse(encodedString.contains("private-sos"))
    }

    @Test
    fun `BLE standby presence beacon has isEmergency false`() {
        val standbyBytes = BleEmergencyBeaconCodec.encodeStandbyPresence("dev-test-1", 1_796_848_000_000L)
        val decoded = BleEmergencyBeaconCodec.decode(standbyBytes)
        assertNotNull(decoded)
        assertFalse(decoded!!.isEmergency)
        assertFalse(decoded.isRelayed)
    }

    @Test
    fun `corrupted checksum or invalid magic returns null`() {
        val valid = BleEmergencyBeaconCodec.encodeStandbyPresence("dev-test-1", 1_796_848_000_000L)
        val badChecksum = valid.copyOf().apply { this[17] = (this[17].toInt() xor 0xFF).toByte() }
        assertNull(BleEmergencyBeaconCodec.decode(badChecksum))

        val wrongMagic = valid.copyOf().apply { this[0] = 'X'.code.toByte() }
        assertNull(BleEmergencyBeaconCodec.decode(wrongMagic))
        assertNull(BleEmergencyBeaconCodec.decode(ByteArray(5)))
    }
}
