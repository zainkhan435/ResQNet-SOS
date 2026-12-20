package com.resqnet.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExtendedDao {
    // 1-to-1 and Group Chat Messages
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMessageIgnore(msg: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY sentAtMs ASC")
    fun observeConversation(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE groupId = :groupId ORDER BY sentAtMs ASC")
    fun observeGroupMessages(groupId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = 'CHECKIN' ORDER BY sentAtMs DESC LIMIT 50")
    fun observeSafeCheckIns(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY sentAtMs DESC LIMIT 200")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE isMine = 1 AND deliveryStatus = 'QUEUED' ORDER BY sentAtMs ASC")
    suspend fun getPendingOutboundChats(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE cloudSynced = 0 ORDER BY sentAtMs ASC LIMIT 100")
    suspend fun getUnsyncedChats(): List<ChatMessageEntity>

    @Query("UPDATE chat_messages SET cloudSynced = 1 WHERE messageId IN (:ids)")
    suspend fun markChatsSynced(ids: List<String>)

    @Query("UPDATE chat_messages SET deliveryStatus = :status WHERE messageId = :messageId")
    suspend fun updateChatDeliveryStatus(messageId: String, status: String)

    @Query("UPDATE chat_messages SET deliveryStatus = 'READ' WHERE conversationId = :conversationId AND isMine = 0 AND deliveryStatus != 'READ'")
    suspend fun markConversationRead(conversationId: String)

    // Groups
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: EmergencyGroupEntity)

    @Query("SELECT * FROM emergency_groups ORDER BY lastActivityMs DESC")
    fun observeGroups(): Flow<List<EmergencyGroupEntity>>

    // Resumable Media Transfers
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMediaTransfer(item: MediaTransferEntity)

    @Query("SELECT * FROM media_transfers WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getMediaTransfer(mediaId: String): MediaTransferEntity?

    @Query("SELECT * FROM media_transfers WHERE parentMessageId = :parentId ORDER BY updatedAtMs DESC")
    fun observeMediaForMessage(parentId: String): Flow<List<MediaTransferEntity>>

    @Query("SELECT * FROM media_transfers WHERE status IN ('PENDING', 'TRANSFERRING') ORDER BY updatedAtMs ASC")
    suspend fun getPendingMediaTransfers(): List<MediaTransferEntity>

    @Query("SELECT * FROM media_transfers ORDER BY updatedAtMs DESC LIMIT 100")
    fun observeAllMediaTransfers(): Flow<List<MediaTransferEntity>>

    // Disaster Mode Device Heartbeats & Missing Device Radar
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeartbeat(hb: DeviceHeartbeatEntity)

    @Query("SELECT * FROM device_heartbeats ORDER BY lastSeenMs DESC")
    fun observeHeartbeats(): Flow<List<DeviceHeartbeatEntity>>

    @Query("SELECT * FROM device_heartbeats")
    suspend fun getAllHeartbeats(): List<DeviceHeartbeatEntity>

    @Query("UPDATE device_heartbeats SET reachabilityStatus = :status WHERE deviceId = :deviceId")
    suspend fun updateHeartbeatStatus(deviceId: String, status: String)

    // Emergency Information Card
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmergencyCard(card: EmergencyCardEntity)

    @Query("SELECT * FROM emergency_cards WHERE deviceId = :deviceId LIMIT 1")
    fun observeEmergencyCard(deviceId: String): Flow<EmergencyCardEntity?>

    @Query("SELECT * FROM emergency_cards WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getEmergencyCard(deviceId: String): EmergencyCardEntity?

    // Location History
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocationPoint(point: LocationHistoryEntity)

    @Query("SELECT * FROM location_history ORDER BY recordedAtMs DESC LIMIT :limit")
    fun observeLocationHistory(limit: Int = 50): Flow<List<LocationHistoryEntity>>
}
