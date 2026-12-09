package com.resqnet.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "peer_events")
data class PeerEventEntity(
    @PrimaryKey(autoGenerate = true)
    val rowId: Long = 0,
    val messageId: String,
    val direction: String, // CREATED, SENT, RECEIVED, FORWARDED, ACK_SENT, ACK_RECEIVED, CLOUD_SYNC
    val peerAddressOrName: String,
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis()
)
