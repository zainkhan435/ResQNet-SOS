package com.resqnet.app

import com.resqnet.app.data.network.TcpTransportEngine
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

class TcpTransportEngineTest {

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun `two TcpTransportEngines perform HELLO handshake and bidirectional SOS plus ACK exchange`() = runBlocking {
        val port = findFreePort()
        val serverKnown = mutableListOf<String>()
        val clientKnown = mutableListOf<String>()

        val responderEngine = TcpTransportEngine(
            port = port,
            deviceIdProvider = { "phone-b-responder" },
            displayNameProvider = { "Responder B" },
            knownIdsProvider = { serverKnown }
        )

        val citizenEngine = TcpTransportEngine(
            port = port,
            deviceIdProvider = { "phone-a-citizen" },
            displayNameProvider = { "Citizen A" },
            knownIdsProvider = { clientKnown }
        )

        try {
            responderEngine.startGroupOwnerServer()
            delay(150)
            citizenEngine.connectToGroupOwner("127.0.0.1")

            withTimeout(5000) {
                responderEngine.status.first { it.connectedPeers.isNotEmpty() && it.connectedPeers[0].deviceId == "phone-a-citizen" }
                citizenEngine.status.first { it.connectedPeers.isNotEmpty() && it.connectedPeers[0].deviceId == "phone-b-responder" }
            }

            val inboundOnResponder = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5000) {
                    responderEngine.inboundPackets.first { it.message.type == MessageType.SOS.name }
                }
            }

            val sos = ProtocolMessage(
                id = "sos-loopback-01",
                type = MessageType.SOS.name,
                origin = "phone-a-citizen",
                name = "Citizen A",
                ts = System.currentTimeMillis(),
                ttl = 3,
                prio = 5,
                cat = EmergencyCategory.MEDICAL.name,
                people = 2,
                injured = 1,
                text = "Loopback TCP test SOS"
            )
            val sentCount = citizenEngine.broadcast(sos)
            assertEquals(1, sentCount)

            val receivedSos = inboundOnResponder.await()
            assertEquals("sos-loopback-01", receivedSos.message.id)

            val inboundOnCitizen = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(5000) {
                    citizenEngine.inboundPackets.first { it.message.type == MessageType.ACK.name }
                }
            }

            val ack = ProtocolMessage(
                id = "ack-loopback-01",
                type = MessageType.ACK.name,
                origin = "phone-b-responder",
                name = "Responder B",
                ts = System.currentTimeMillis(),
                ttl = 3,
                ref = "sos-loopback-01",
                ackStatus = AckStatus.RESPONDER_ACK.name,
                text = "On the way"
            )
            val ackSent = responderEngine.broadcast(ack)
            assertEquals(1, ackSent)

            val receivedAck = inboundOnCitizen.await()
            assertEquals("sos-loopback-01", receivedAck.message.ref)
            assertEquals(AckStatus.RESPONDER_ACK.name, receivedAck.message.ackStatus)

            citizenEngine.stopAllConnections()
            withTimeout(3000) {
                responderEngine.status.first { it.connectedPeers.isEmpty() }
            }
            assertTrue(responderEngine.status.value.connectedPeers.isEmpty())
        } finally {
            citizenEngine.shutdown()
            responderEngine.shutdown()
        }
    }
}
