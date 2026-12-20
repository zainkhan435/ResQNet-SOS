package com.resqnet.app

import com.resqnet.app.data.network.MeshRoutingPolicy
import com.resqnet.app.data.network.PriorityPacketScheduler
import com.resqnet.app.data.network.RelayCandidate
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.domain.model.ValidationResult
import com.resqnet.app.security.OfflineSecurityManager
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSecurityAndRoutingTest {

    @Test
    fun `ECDH P256 key exchange derives matching AES-256-GCM session keys and rejects tampered signatures`() {
        val alice = OfflineSecurityManager.generateEcdhP256KeyPair()
        val bob = OfflineSecurityManager.generateEcdhP256KeyPair()

        val alicePubB64 = OfflineSecurityManager.encodePublicKey(alice.public)
        val bobPubB64 = OfflineSecurityManager.encodePublicKey(bob.public)

        val alicePayload = "alice|1700000000|nonceA|$alicePubB64"
        val aliceSig = OfflineSecurityManager.signEcdsa(alicePayload, alice.private)
        assertTrue(OfflineSecurityManager.verifyEcdsa(alicePayload, aliceSig, alice.public))
        assertFalse(OfflineSecurityManager.verifyEcdsa(alicePayload + "tampered", aliceSig, alice.public))

        val secretAB = OfflineSecurityManager.deriveEcdhSharedSecret(alice.private, bob.public)
        val secretBA = OfflineSecurityManager.deriveEcdhSharedSecret(bob.private, alice.public)
        assertArrayEquals(secretAB, secretBA)

        val keyAB = OfflineSecurityManager.hkdfSha256(secretAB, info = "resqnet-dm-v2".toByteArray())
        val keyBA = OfflineSecurityManager.hkdfSha256(secretBA, info = "resqnet-dm-v2".toByteArray())
        assertEquals(32, keyAB.size)
        assertArrayEquals(keyAB, keyBA)

        val secretMsg = "Trapped on 2nd floor, send medical kit."
        val cipher = OfflineSecurityManager.encryptWithKey(secretMsg, keyAB)
        assertEquals(secretMsg, OfflineSecurityManager.decryptWithKey(cipher, keyBA))

        val wrongKey = OfflineSecurityManager.hkdfSha256("other-secret".toByteArray())
        assertNull(OfflineSecurityManager.decryptWithKey(cipher, wrongKey))

        // Binary payload encryption (media keys/chunks)
        val raw = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val encBytes = OfflineSecurityManager.encryptBytesGcm(raw, keyAB)
        assertArrayEquals(raw, OfflineSecurityManager.decryptBytesGcm(encBytes, keyBA))
    }

    @Test
    fun `replay cache accepts fresh unique nonce and rejects duplicates or expired timestamps`() {
        val cache = OfflineSecurityManager.ReplayProtectionCache(maxEntries = 10)
        val now = 1_760_000_000_000L
        assertTrue(cache.checkAndRecord("n-1", now - 5_000L, now))
        assertFalse(cache.checkAndRecord("n-1", now - 4_000L, now))
        assertFalse(cache.checkAndRecord("n-old", now - (15 * 60 * 1000L), now))
        assertFalse(cache.checkAndRecord("", now, now))
        assertTrue(cache.checkAndRecord("n-2", now, now))
    }

    @Test
    fun `priority scheduler orders P5 SOS ahead of chat, heartbeat, and bulk media chunks`() {
        val scheduler = PriorityPacketScheduler()
        scheduler.enqueue(ProtocolMessage(id = "mc-1", type = MessageType.MEDIA_CHUNK.name, origin = "a", mediaKind = "PHOTO"))
        scheduler.enqueue(ProtocolMessage(id = "vc-1", type = MessageType.MEDIA_CHUNK.name, origin = "a", mediaKind = "VOICE_NOTE"))
        scheduler.enqueue(ProtocolMessage(id = "ch-1", type = MessageType.CHAT_DIRECT.name, origin = "a", text = "hi"))
        scheduler.enqueue(ProtocolMessage(id = "hb-1", type = MessageType.HEARTBEAT.name, origin = "a"))
        scheduler.enqueue(ProtocolMessage(id = "ack-1", type = MessageType.ACK.name, origin = "b", ref = "s1"))
        scheduler.enqueue(ProtocolMessage(id = "sos-p5", type = MessageType.SOS.name, origin = "a", prio = 5, cat = EmergencyCategory.TRAPPED.name, text = "help"))

        assertEquals("sos-p5", scheduler.pollNext()?.message?.id)
        assertEquals("ack-1", scheduler.pollNext()?.message?.id)
        assertEquals("ch-1", scheduler.pollNext()?.message?.id)
        assertEquals("hb-1", scheduler.pollNext()?.message?.id)
        assertEquals("vc-1", scheduler.pollNext()?.message?.id)
        assertEquals("mc-1", scheduler.pollNext()?.message?.id)
        assertNull(scheduler.pollNext())
    }

    @Test
    fun `mesh routing policy ranks relays by connectivity RSSI battery and suppresses loops and storms`() {
        val now = 1_760_000_000_000L
        val policy = MeshRoutingPolicy(maxForwardsPerMessage = 2, maxCriticalForwardsPerMessage = 4, duplicateWindowMs = 60_000L)

        val candidates = listOf(
            RelayCandidate("low-bat", "LowBat", rssiDbm = -50, batteryPercent = 5, isTcpConnected = false, lastSeenMs = now - 5_000),
            RelayCandidate("best-tcp", "BestTcp", rssiDbm = -58, batteryPercent = 80, isTcpConnected = true, lastSeenMs = now - 5_000),
            RelayCandidate("stale", "Stale", rssiDbm = -70, batteryPercent = 90, isTcpConnected = false, lastSeenMs = now - 300_000)
        )

        val rankedChat = policy.scoreRelays(candidates, messagePriority = 2, nowMs = now)
        assertEquals("best-tcp", rankedChat.first().candidate.deviceId)
        assertTrue(rankedChat.first().eligible)
        assertFalse(rankedChat.first { it.candidate.deviceId == "low-bat" }.eligible)
        assertFalse(rankedChat.first { it.candidate.deviceId == "stale" }.eligible)

        // Critical P5 SOS unlocks low-battery relays
        val rankedSos = policy.scoreRelays(candidates, messagePriority = 5, nowMs = now)
        assertTrue(rankedSos.first { it.candidate.deviceId == "low-bat" }.eligible)

        // Loop prevention & storm suppression
        val chatMsg = ProtocolMessage(id = "c1", type = MessageType.CHAT_GROUP.name, origin = "a", ttl = 2, text = "update")
        assertTrue(policy.shouldForwardFrame(chatMsg, ownDeviceId = "b", nowMs = now))
        assertFalse(policy.shouldForwardFrame(chatMsg, ownDeviceId = "b", nowMs = now + 10_000L)) // cooldown window

        val looped = chatMsg.copy(id = "c2", relayPath = listOf("a", "b"))
        assertFalse(policy.shouldForwardFrame(looped, ownDeviceId = "b", nowMs = now))

        val criticalSos = ProtocolMessage(id = "s5", type = MessageType.SOS.name, origin = "a", prio = 5, ttl = 3, text = "critical")
        assertTrue(policy.shouldForwardFrame(criticalSos, ownDeviceId = "b", nowMs = now))
        assertTrue(policy.shouldForwardFrame(criticalSos, ownDeviceId = "b", nowMs = now + 1_000L))
        assertNotNull(OfflineSecurityManager.encodePublicKey(OfflineSecurityManager.getOrCreateLocalIdentity().public))
    }

    @Test
    fun `TOFU pinning rejects spoofed key replacement and safety number is symmetric`() {
        val peerId = "tofu-peer-test-1"
        OfflineSecurityManager.clearPeerSession(peerId, removePin = true)
        val legitimate = OfflineSecurityManager.generateEcdhP256KeyPair()
        val attacker = OfflineSecurityManager.generateEcdhP256KeyPair()
        val legPub = OfflineSecurityManager.encodePublicKey(legitimate.public)
        val atkPub = OfflineSecurityManager.encodePublicKey(attacker.public)
        val legPayload = "$peerId|1760000000000|n1|$legPub"
        val atkPayload = "$peerId|1760000001000|n2|$atkPub"

        assertTrue(
            OfflineSecurityManager.registerAuthenticatedPeer(
                peerId, legPub, OfflineSecurityManager.ALG_ECDH_P256, legPayload,
                OfflineSecurityManager.signEcdsa(legPayload, legitimate.private)
            )
        )
        // Attacker presenting a different valid self-signed key for the same deviceId must be REJECTED
        assertFalse(
            OfflineSecurityManager.registerAuthenticatedPeer(
                peerId, atkPub, OfflineSecurityManager.ALG_ECDH_P256, atkPayload,
                OfflineSecurityManager.signEcdsa(atkPayload, attacker.private)
            )
        )
        val fpAB = OfflineSecurityManager.computeSafetyNumber(legPub, atkPub)
        val fpBA = OfflineSecurityManager.computeSafetyNumber(atkPub, legPub)
        assertEquals(fpAB, fpBA)
        assertEquals(14, fpAB.length) // xxxx-xxxx-xxxx
        OfflineSecurityManager.clearPeerSession(peerId, removePin = true)
    }

    @Test
    fun `WIFI_DIRECT_EMERGENCY validates text length and ranks ahead of CHAT_DIRECT`() {
        val scheduler = PriorityPacketScheduler()
        val chat = ProtocolMessage(
            id = "chat-norm",
            type = MessageType.CHAT_DIRECT.name,
            origin = "dev-a",
            text = "Normal message"
        )
        val wifiEmergency = ProtocolMessage(
            id = "wde-1",
            type = MessageType.WIFI_DIRECT_EMERGENCY.name,
            origin = "dev-a",
            ts = 1_760_000_000_000L,
            text = "Urgent road blockage near hospital gate"
        )
        val safeCheckin = ProtocolMessage(
            id = "safe-1",
            type = MessageType.SAFE_CHECKIN.name,
            origin = "dev-a",
            text = "I am safe"
        )
        scheduler.enqueue(chat)
        scheduler.enqueue(wifiEmergency)
        scheduler.enqueue(safeCheckin)

        assertEquals("wde-1", scheduler.pollNext()?.message?.id)
        assertEquals("safe-1", scheduler.pollNext()?.message?.id)
        assertEquals("chat-norm", scheduler.pollNext()?.message?.id)

        assertEquals(ValidationResult.Valid, ProtocolCodec.validate(wifiEmergency))
        assertTrue(ProtocolCodec.validate(wifiEmergency.copy(text = "   ")) is ValidationResult.Invalid)
        assertTrue(ProtocolCodec.validate(wifiEmergency.copy(text = "x".repeat(2001))) is ValidationResult.Invalid)
    }
}
