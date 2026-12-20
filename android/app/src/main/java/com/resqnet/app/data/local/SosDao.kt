package com.resqnet.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.NotificationLifecycleState
import kotlinx.coroutines.flow.Flow

@Dao
interface SosDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: SosEntity): Long

    @Query("SELECT * FROM sos_reports ORDER BY priority DESC, createdAtMs DESC")
    fun observeAllByPriority(): Flow<List<SosEntity>>

    @Query("SELECT * FROM sos_reports ORDER BY createdAtMs DESC")
    fun observeAllByNewest(): Flow<List<SosEntity>>

    @Query("SELECT * FROM sos_reports WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<SosEntity?>

    @Query("SELECT * FROM sos_reports WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SosEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM sos_reports WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Query("SELECT COUNT(*) FROM sos_reports")
    suspend fun countAll(): Int

    @Query("SELECT id FROM sos_reports WHERE expiresAtMs > :nowMs ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun getRecentIds(limit: Int = 150, nowMs: Long = System.currentTimeMillis()): List<String>

    @Query("SELECT id FROM sos_reports")
    suspend fun getAllIds(): List<String>

    @Query("SELECT * FROM sos_reports WHERE id IN (:ids) ORDER BY createdAtMs ASC")
    suspend fun getByIds(ids: List<String>): List<SosEntity>

    @Query("SELECT * FROM sos_reports WHERE localStatus IN ('CREATED', 'QUEUED', 'SENDING') AND expiresAtMs > :nowMs ORDER BY createdAtMs ASC")
    suspend fun getPendingOutbound(nowMs: Long = System.currentTimeMillis()): List<SosEntity>

    @Query(
        "SELECT * FROM sos_reports WHERE cloudStatus IN ('PENDING', 'FAILED') ORDER BY createdAtMs ASC"
    )
    suspend fun getPendingCloudSync(): List<SosEntity>

    @Query(
        "UPDATE sos_reports SET localStatus = :newStatus, deliveredAtMs = COALESCE(:deliveredAtMs, deliveredAtMs) WHERE id = :id"
    )
    suspend fun updateLocalStatusRaw(id: String, newStatus: LocalDeliveryStatus, deliveredAtMs: Long? = null)

    @Transaction
    suspend fun advanceLocalStatus(id: String, nextStatus: LocalDeliveryStatus): Boolean {
        val current = getById(id) ?: return false
        if (!current.localStatus.canAdvanceTo(nextStatus)) return false
        val delivMs = if (nextStatus == LocalDeliveryStatus.DELIVERED_TO_PEER) System.currentTimeMillis() else null
        updateLocalStatusRaw(id, nextStatus, delivMs)
        return true
    }

    @Query(
        "UPDATE sos_reports SET forwardedToCount = forwardedToCount + :delta, forwardedThroughRelay = 1 WHERE id = :id"
    )
    suspend fun incrementForwardedToCount(id: String, delta: Int)

    @Query("UPDATE sos_reports SET reachedDevicesCsv = :reachedCsv, forwardedThroughRelay = :relayed WHERE id = :id")
    suspend fun updateReachedDevices(id: String, reachedCsv: String, relayed: Boolean)

    @Query("UPDATE sos_reports SET s3AttachmentKey = :key WHERE id = :id")
    suspend fun updateAttachmentKey(id: String, key: String)

    @Query("UPDATE sos_reports SET beaconBroadcasted = 1 WHERE id = :id")
    suspend fun markBeaconBroadcasted(id: String)

    @Query("UPDATE sos_reports SET detectedViaBle = 1 WHERE id = :id")
    suspend fun markDetectedViaBle(id: String)

    @Query(
        "SELECT * FROM sos_reports WHERE ackStatus != 'RESOLVED' AND expiresAtMs > :nowMs AND (isMine = 1 OR ttl > 0) ORDER BY priority DESC, createdAtMs DESC LIMIT 5"
    )
    suspend fun getActiveSosForBeacon(nowMs: Long = System.currentTimeMillis()): List<SosEntity>

    @Transaction
    suspend fun recordReachedDevices(id: String, deviceLabels: List<String>, viaRelay: Boolean = false): Boolean {
        val current = getById(id) ?: return false
        val merged = (current.reachedDevicesList() + deviceLabels)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val csv = SosEntity.encodeCsv(merged)
        val isRelayed = current.forwardedThroughRelay || viaRelay || merged.size > 1
        if (csv == current.reachedDevicesCsv && isRelayed == current.forwardedThroughRelay) {
            return false
        }
        updateReachedDevices(id, csv, isRelayed)
        return true
    }

    @Query(
        """
        UPDATE sos_reports
        SET ackStatus = :ackStatus,
            ackMessageId = :ackMessageId,
            ackBy = :ackBy,
            ackNote = :ackNote,
            ackAtMs = :ackAtMs,
            localStatus = :localStatus,
            cloudStatus = CASE WHEN cloudStatus = 'SYNCED_TO_AWS' OR cloudStatus = 'SYNCED' THEN 'PENDING' ELSE cloudStatus END
        WHERE id = :sosId
        """
    )
    suspend fun applyAckInternal(
        sosId: String,
        ackStatus: AckStatus,
        ackMessageId: String,
        ackBy: String?,
        ackNote: String?,
        ackAtMs: Long,
        localStatus: LocalDeliveryStatus
    )

    @Transaction
    suspend fun applyAckMonotonic(
        sosId: String,
        ackStatus: AckStatus,
        ackMessageId: String,
        ackBy: String?,
        ackNote: String?,
        ackAtMs: Long
    ): Boolean {
        val existing = getById(sosId) ?: return false
        if (existing.ackStatus == AckStatus.RESOLVED && ackStatus != AckStatus.RESOLVED) {
            return false
        }
        if (existing.ackStatus == ackStatus) {
            return false
        }
        val targetLocal = when (ackStatus) {
            AckStatus.RESPONDER_ACK ->
                if (existing.localStatus.canAdvanceTo(LocalDeliveryStatus.ACKNOWLEDGED)) {
                    LocalDeliveryStatus.ACKNOWLEDGED
                } else existing.localStatus
            AckStatus.RESOLVED -> LocalDeliveryStatus.RESOLVED
            AckStatus.NONE -> existing.localStatus
        }
        applyAckInternal(sosId, ackStatus, ackMessageId, ackBy, ackNote, ackAtMs, targetLocal)
        return true
    }

    @Query(
        """
        UPDATE sos_reports
        SET cloudStatus = :status,
            cloudError = :error,
            cloudRetryCount = :retryCount,
            lastCloudAttemptMs = :attemptMs,
            syncedAtMs = COALESCE(:syncedAtMs, syncedAtMs)
        WHERE id = :id
        """
    )
    suspend fun updateCloudStatus(
        id: String,
        status: CloudSyncStatus,
        error: String?,
        retryCount: Int,
        attemptMs: Long,
        syncedAtMs: Long?
    )

    @Insert
    suspend fun insertEvent(event: PeerEventEntity)

    @Query("SELECT * FROM peer_events ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecentEvents(limit: Int = 100): Flow<List<PeerEventEntity>>

    @Query("DELETE FROM sos_reports WHERE id LIKE 'demo-%'")
    suspend fun deleteSyntheticDemos()

    @Query("UPDATE sos_reports SET notificationState = :state, alertSilenced = :silenced WHERE id = :id")
    suspend fun updateNotificationState(id: String, state: NotificationLifecycleState, silenced: Boolean)

    @Query("UPDATE sos_reports SET voiceNoteKey = :key WHERE id = :id")
    suspend fun updateVoiceNoteKey(id: String, key: String)

    @Query("UPDATE sos_reports SET claimedByResponderId = :respId, claimedByResponderName = :respName, responderClaimStatus = :status WHERE id = :id")
    suspend fun updateResponderClaim(id: String, respId: String, respName: String, status: String)
}
