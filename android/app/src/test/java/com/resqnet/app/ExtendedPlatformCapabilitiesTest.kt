package com.resqnet.app

import com.resqnet.app.ai.MultilingualEmergencyCatalog
import com.resqnet.app.ai.OfflineAiEngine
import com.resqnet.app.data.network.PriorityPacketScheduler
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedPlatformCapabilitiesTest {

    @Test
    fun prioritySchedulerOrdersLifeThreateningSosAheadOfMedia() {
        val scheduler = PriorityPacketScheduler()
        val mediaChunk = ProtocolMessage(
            id = "chunk-1",
            type = MessageType.MEDIA_CHUNK.name,
            origin = "dev-a",
            mediaKind = "PHOTO"
        )
        val chat = ProtocolMessage(
            id = "chat-1",
            type = MessageType.CHAT_DIRECT.name,
            origin = "dev-a",
            text = "Are you okay?"
        )
        val criticalSos = ProtocolMessage(
            id = "sos-1",
            type = MessageType.SOS.name,
            origin = "dev-a",
            prio = 5,
            cat = EmergencyCategory.TRAPPED.name,
            text = "Trapped in basement"
        )
        val missingAlert = ProtocolMessage(
            id = "miss-1",
            type = MessageType.MISSING_ALERT.name,
            origin = "dev-a",
            text = "Device lost"
        )

        scheduler.enqueue(mediaChunk)
        scheduler.enqueue(chat)
        scheduler.enqueue(missingAlert)
        scheduler.enqueue(criticalSos)

        assertEquals("sos-1", scheduler.pollNext()?.message?.id)
        assertEquals("miss-1", scheduler.pollNext()?.message?.id)
        assertEquals("chat-1", scheduler.pollNext()?.message?.id)
        assertEquals("chunk-1", scheduler.pollNext()?.message?.id)
    }

    @Test
    fun extendedProtocolFramesSerializeAndRoundTrip() {
        val safeCheckIn = ProtocolMessage(
            id = "safe-101",
            type = MessageType.SAFE_CHECKIN.name,
            origin = "dev-b",
            name = "Responder B",
            text = "I AM SAFE at relief camp"
        )
        val line = ProtocolCodec.encodeNdjson(safeCheckIn)
        val decoded = ProtocolCodec.decodeLine(line).getOrThrow()
        assertEquals(MessageType.SAFE_CHECKIN.name, decoded.type)
        assertEquals("safe-101", decoded.id)
    }

    @Test
    fun offlineAiFallbackAndMultilingualCatalogWorkWithoutNetwork() {
        val medical = OfflineAiEngine.analyzeOffline("Severe bleeding and unconscious person", "hi")
        assertEquals(EmergencyCategory.MEDICAL, medical.suggestedCategory)
        assertTrue(medical.advice.contains("First-Aid", ignoreCase = true))

        val knSafe = MultilingualEmergencyCatalog.phrase("i_am_safe", "kn")
        val taTrapped = MultilingualEmergencyCatalog.phrase("trapped_help", "ta")
        assertTrue(knSafe.isNotBlank())
        assertTrue(taTrapped.isNotBlank())
    }
}
