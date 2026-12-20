package com.resqnet.app.data.network

import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolMessage
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicLong

/**
 * Schedules outbound P2P TCP frames by disaster-response urgency:
 * 1. Life-threatening SOS (P5 -> P1)
 * 2. Missing-device investigation alerts
 * 3. Responder claims & acknowledgements
 * 4. "I Am Safe" check-ins & direct/group text messages
 * 5. Discovery handshakes (HELLO/HAVE) & Heartbeats
 * 6. Media headers & chunks (voice notes prioritized ahead of photos)
 */
class PriorityPacketScheduler {
    private val seq = AtomicLong(0L)

    data class PrioritizedFrame(
        val urgencyRank: Int,
        val sequenceNumber: Long,
        val targetSocketId: String?,
        val excludeSocketId: String?,
        val isForward: Boolean,
        val message: ProtocolMessage
    ) : Comparable<PrioritizedFrame> {
        override fun compareTo(other: PrioritizedFrame): Int {
            val rankCmp = urgencyRank.compareTo(other.urgencyRank)
            return if (rankCmp != 0) rankCmp else sequenceNumber.compareTo(other.sequenceNumber)
        }
    }

    private val queue = PriorityBlockingQueue<PrioritizedFrame>()

    fun enqueue(
        message: ProtocolMessage,
        targetSocketId: String? = null,
        excludeSocketId: String? = null,
        isForward: Boolean = false
    ) {
        queue.offer(
            PrioritizedFrame(
                urgencyRank = rankFor(message),
                sequenceNumber = seq.incrementAndGet(),
                targetSocketId = targetSocketId,
                excludeSocketId = excludeSocketId,
                isForward = isForward,
                message = message
            )
        )
    }

    fun pollNext(): PrioritizedFrame? = queue.poll()
    fun size(): Int = queue.size

    companion object {
        fun rankFor(msg: ProtocolMessage): Int = when (MessageType.fromWire(msg.type)) {
            MessageType.SOS -> {
                val p = (msg.prio ?: 3).coerceIn(1, 5)
                10 + (5 - p) // P5 -> 10, P4 -> 11, ..., P1 -> 14
            }
            MessageType.WIFI_DIRECT_EMERGENCY -> 18
            MessageType.MISSING_ALERT -> 20
            MessageType.RESPONDER_CLAIM, MessageType.ACK -> 25
            MessageType.SAFE_CHECKIN -> 30
            MessageType.CHAT_DIRECT, MessageType.CHAT_GROUP -> 35
            MessageType.HELLO, MessageType.HAVE, MessageType.HEARTBEAT -> 45
            MessageType.MEDIA_ACK -> 50
            MessageType.MEDIA_HEADER -> if (msg.mediaKind == "VOICE_NOTE") 60 else 70
            MessageType.MEDIA_CHUNK -> if (msg.mediaKind == "VOICE_NOTE") 65 else 75
            null -> 99
        }
    }
}
