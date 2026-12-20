package com.resqnet.app.data.local

import androidx.room.TypeConverter
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.CloudSyncStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.LocalDeliveryStatus
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.NotificationLifecycleState

class Converters {
    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType =
        MessageType.fromWire(value) ?: MessageType.SOS

    @TypeConverter
    fun fromCategory(value: EmergencyCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): EmergencyCategory =
        EmergencyCategory.fromWire(value) ?: EmergencyCategory.OTHER

    @TypeConverter
    fun fromLocalStatus(value: LocalDeliveryStatus): String = value.name

    @TypeConverter
    fun toLocalStatus(value: String): LocalDeliveryStatus = when (value) {
        "SENT" -> LocalDeliveryStatus.SENDING
        "DELIVERED" -> LocalDeliveryStatus.DELIVERED_TO_PEER
        else -> LocalDeliveryStatus.entries.firstOrNull { it.name == value } ?: LocalDeliveryStatus.QUEUED
    }

    @TypeConverter
    fun fromAckStatus(value: AckStatus): String = value.name

    @TypeConverter
    fun toAckStatus(value: String): AckStatus =
        AckStatus.fromWire(value) ?: AckStatus.NONE

    @TypeConverter
    fun fromCloudStatus(value: CloudSyncStatus): String = value.name

    @TypeConverter
    fun toCloudStatus(value: String): CloudSyncStatus = when (value) {
        "SYNCED" -> CloudSyncStatus.SYNCED_TO_AWS
        else -> CloudSyncStatus.entries.firstOrNull { it.name == value } ?: CloudSyncStatus.PENDING
    }

    @TypeConverter
    fun fromNotificationState(value: NotificationLifecycleState): String = value.name

    @TypeConverter
    fun toNotificationState(value: String): NotificationLifecycleState =
        NotificationLifecycleState.fromString(value)
}
