package com.resqnet.app

import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.domain.model.SeverityCalculator
import com.resqnet.app.domain.model.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolCodecTest {

    @Test
    fun `encodeNdjson produces single line and decodes identically`() {
        val original = ProtocolMessage(
            id = "sos-123",
            type = MessageType.SOS.name,
            origin = "dev-a",
            name = "Citizen A",
            ts = 1765301400000L,
            ttl = 3,
            prio = 5,
            cat = EmergencyCategory.TRAPPED.name,
            people = 4,
            injured = 2,
            text = "Line one\nLine two",
            loc = GeoLocation(24.8607, 67.0011, 10f)
        )

        val ndjson = ProtocolCodec.encodeNdjson(original)
        assertTrue(ndjson.endsWith("\n"))
        assertEquals(1, ndjson.count { it == '\n' })

        val decoded = ProtocolCodec.decodeLine(ndjson).getOrThrow()
        assertEquals("sos-123", decoded.id)
        assertEquals("TRAPPED", decoded.cat)
        assertEquals(4, decoded.people)
        assertEquals(24.8607, decoded.loc!!.lat, 0.0001)
    }

    @Test
    fun `decodeLine ignores unknown fields for forward compatibility`() {
        val raw = """{"v":1,"id":"h1","type":"HELLO","origin":"dev-b","ts":1000,"ttl":0,"futureField":"ok"}"""
        val decoded = ProtocolCodec.decodeLine(raw)
        assertTrue(decoded.isSuccess)
        assertEquals("HELLO", decoded.getOrThrow().type)
    }

    @Test
    fun `validate rejects unsupported version, invalid category, and out-of-range coords`() {
        val invalid = ProtocolMessage(
            v = 99,
            id = "",
            type = "SOS",
            origin = "dev-a",
            ts = -5,
            ttl = 9,
            cat = "UNKNOWN_CAT",
            people = 0,
            injured = -1,
            text = "   ",
            loc = GeoLocation(95.0, 190.0)
        )
        val result = ProtocolCodec.validate(invalid)
        assertTrue(result is ValidationResult.Invalid)
        val errors = (result as ValidationResult.Invalid).errors
        assertTrue(errors.size >= 6)
    }

    @Test
    fun `ACK requires ref and valid ackStatus`() {
        val badAck = ProtocolMessage(
            id = "ack-1",
            type = MessageType.ACK.name,
            origin = "dev-b",
            ts = 1000L,
            ref = null,
            ackStatus = "INVALID"
        )
        assertTrue(ProtocolCodec.validate(badAck) is ValidationResult.Invalid)

        val goodAck = badAck.copy(ref = "sos-123", ackStatus = AckStatus.RESPONDER_ACK.name)
        assertEquals(ValidationResult.Valid, ProtocolCodec.validate(goodAck))
    }

    @Test
    fun `decrementForForward respects TTL and ignores HELLO`() {
        val sos = ProtocolMessage(
            id = "sos-1",
            type = "SOS",
            origin = "dev-a",
            ts = 1000L,
            ttl = 1,
            cat = "FIRE",
            people = 1,
            injured = 0,
            text = "Fire"
        )
        val hop1 = ProtocolCodec.decrementForForward(sos)
        assertNotNull(hop1)
        assertEquals(0, hop1!!.ttl)
        assertNull(ProtocolCodec.decrementForForward(hop1))

        val hello = ProtocolMessage(id = "h1", type = "HELLO", origin = "dev-a", ts = 1000L, ttl = 2)
        assertNull(ProtocolCodec.decrementForForward(hello))
    }

    @Test
    fun `severity calculation and monotonic status progression work deterministically`() {
        assertEquals(5, SeverityCalculator.calculate(EmergencyCategory.TRAPPED, 2, 1))
        assertEquals(5, SeverityCalculator.calculate(EmergencyCategory.ACCIDENT, 1, 1))
        assertEquals(2, SeverityCalculator.calculate(EmergencyCategory.SUPPLIES, 1, 0))
        assertEquals(4, SeverityCalculator.calculate(EmergencyCategory.SUPPLIES, 6, 1))

        assertTrue(LocalDeliveryStatus.CREATED.canAdvanceTo(LocalDeliveryStatus.QUEUED))
        assertTrue(LocalDeliveryStatus.QUEUED.canAdvanceTo(LocalDeliveryStatus.SENDING))
        assertTrue(LocalDeliveryStatus.SENDING.canAdvanceTo(LocalDeliveryStatus.DELIVERED_TO_PEER))
        assertTrue(LocalDeliveryStatus.DELIVERED_TO_PEER.canAdvanceTo(LocalDeliveryStatus.ACKNOWLEDGED))
        assertTrue(!LocalDeliveryStatus.RESOLVED.canAdvanceTo(LocalDeliveryStatus.ACKNOWLEDGED))
    }
}
