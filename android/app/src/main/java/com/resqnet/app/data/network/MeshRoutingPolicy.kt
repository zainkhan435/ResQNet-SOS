package com.resqnet.app.data.network

import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage
import java.util.concurrent.ConcurrentHashMap

data class RelayCandidate(
    val deviceId: String,
    val displayName: String,
    val rssiDbm: Int?,
    val batteryPercent: Int?,
    val isTcpConnected: Boolean,
    val lastSeenMs: Long
)

data class ScoredRelay(
    val candidate: RelayCandidate,
    val score: Int,
    val eligible: Boolean,
    val reason: String
)

/**
 * Intelligent offline relay selection and storm suppression policy.
 * Preserves existing TTL and UUID deduplication while prioritizing:
 * - Emergency SOS (P4-P5 bypass battery conservation and strict throttling)
 * - Strong BLE RSSI & active TCP Wi-Fi Direct links
 * - Devices with healthier battery levels and recent heartbeats
 */
class MeshRoutingPolicy(
    private val maxForwardsPerMessage: Int = 3,
    private val maxCriticalForwardsPerMessage: Int = 6,
    private val duplicateWindowMs: Long = 60_000L
) {
    private val forwardCounts = ConcurrentHashMap<String, Int>()
    private val lastForwardAtMs = ConcurrentHashMap<String, Long>()

    fun scoreRelays(
        candidates: List<RelayCandidate>,
        messagePriority: Int,
        nowMs: Long = System.currentTimeMillis()
    ): List<ScoredRelay> {
        val isCritical = messagePriority >= 4
        return candidates.map { c ->
            var score = 0
            if (c.isTcpConnected) score += 30

            val rssi = c.rssiDbm
            if (rssi != null) {
                score += when {
                    rssi >= -60 -> 25
                    rssi >= -75 -> 18
                    rssi >= -88 -> 10
                    else -> 2
                }
            }

            val bat = c.batteryPercent
            if (bat != null) {
                score += when {
                    bat >= 50 -> 20
                    bat >= 25 -> 12
                    bat >= 15 -> 4
                    isCritical -> -5
                    else -> -25
                }
            }

            val ageMs = (nowMs - c.lastSeenMs).coerceAtLeast(0L)
            score += when {
                ageMs <= 30_000L -> 15
                ageMs <= 90_000L -> 8
                ageMs <= 150_000L -> -5
                else -> -20
            }

            if (isCritical) score += 10

            val lowBatteryBlocked = !isCritical && bat != null && bat < 10
            val staleBlocked = !c.isTcpConnected && ageMs > 180_000L
            val eligible = !lowBatteryBlocked && !staleBlocked
            val reason = when {
                lowBatteryBlocked -> "Deferred: low battery (${bat}%)"
                staleBlocked -> "Skipped: stale heartbeat"
                c.isTcpConnected -> "Preferred: active Wi-Fi Direct link"
                else -> "Eligible BLE-discovered relay"
            }
            ScoredRelay(c, score, eligible, reason)
        }.sortedWith(compareByDescending<ScoredRelay> { it.eligible }.thenByDescending { it.score })
    }

    fun shouldForwardFrame(
        message: ProtocolMessage,
        ownDeviceId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        // Note: decrementForForward already returns null when incoming ttl <= 0,
        // so ttl == 0 here represents a valid final-hop delivery (e.g. HAVE receipt or last SOS hop).
        if (message.ttl < 0 || message.ttl > ProtocolConstants.MAX_TTL) return false
        if (message.relayPath?.contains(ownDeviceId) == true) return false

        val type = MessageType.fromWire(message.type) ?: return false
        val isEmergency = (type == MessageType.SOS && (message.prio ?: 3) >= 4) ||
            type == MessageType.MISSING_ALERT

        // Never forward single-hop handshake/media-ack/heartbeat packets;
        // HAVE receipts ARE forwarded so origin A learns about multi-hop C delivery.
        if (type == MessageType.HELLO || type == MessageType.MEDIA_ACK || type == MessageType.HEARTBEAT) {
            return false
        }

        val currentCount = forwardCounts.getOrDefault(message.id, 0)
        val cap = if (isEmergency) maxCriticalForwardsPerMessage else maxForwardsPerMessage
        if (currentCount >= cap) return false

        val prevMs = lastForwardAtMs[message.id]
        if (!isEmergency && prevMs != null && (nowMs - prevMs) < duplicateWindowMs) {
            return false
        }

        forwardCounts[message.id] = currentCount + 1
        lastForwardAtMs[message.id] = nowMs
        if (forwardCounts.size > MAX_CACHE_ENTRIES) {
            pruneOldEntries(nowMs)
        }
        return true
    }

    private fun pruneOldEntries(nowMs: Long) {
        val cutoff = nowMs - duplicateWindowMs * 5
        val staleKeys = lastForwardAtMs.entries
            .filter { it.value < cutoff }
            .map { it.key }
        staleKeys.forEach {
            lastForwardAtMs.remove(it)
            forwardCounts.remove(it)
        }
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 2048
    }
}
