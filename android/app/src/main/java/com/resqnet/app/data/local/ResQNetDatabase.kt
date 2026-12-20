package com.resqnet.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SosEntity::class,
        PeerEventEntity::class,
        ChatMessageEntity::class,
        EmergencyGroupEntity::class,
        MediaTransferEntity::class,
        DeviceHeartbeatEntity::class,
        EmergencyCardEntity::class,
        LocationHistoryEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ResQNetDatabase : RoomDatabase() {
    abstract fun sosDao(): SosDao
    abstract fun extendedDao(): ExtendedDao

    companion object {
        const val DATABASE_NAME = "resqnet.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN hopCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN forwardedFrom TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN forwardedToCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN deliveredAtMs INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sos_reports_cloudStatus ON sos_reports(cloudStatus)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN expiresAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE sos_reports SET expiresAtMs = createdAtMs + 86400000 WHERE expiresAtMs = 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN relayPathCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN reachedDevicesCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN forwardedThroughRelay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN localAttachmentUri TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN s3AttachmentKey TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN beaconBroadcasted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN detectedViaBle INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN notificationState TEXT NOT NULL DEFAULT 'RECEIVED'")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN alertSilenced INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN voiceNoteUri TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN voiceNoteKey TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN voiceNoteDurationSec INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN claimedByResponderId TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN claimedByResponderName TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN responderClaimStatus TEXT")
                db.execSQL("ALTER TABLE sos_reports ADD COLUMN locationAltitude REAL")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_messages (
                        messageId TEXT NOT NULL PRIMARY KEY,
                        channelType TEXT NOT NULL,
                        conversationId TEXT NOT NULL,
                        senderDeviceId TEXT NOT NULL,
                        senderName TEXT,
                        recipientDeviceId TEXT,
                        groupId TEXT,
                        contentType TEXT NOT NULL,
                        textBody TEXT,
                        mediaLocalPath TEXT,
                        mediaId TEXT,
                        mediaDurationSec INTEGER NOT NULL DEFAULT 0,
                        latitude REAL,
                        longitude REAL,
                        accuracyMeters REAL,
                        deliveryStatus TEXT NOT NULL DEFAULT 'QUEUED',
                        encrypted INTEGER NOT NULL DEFAULT 0,
                        isMine INTEGER NOT NULL DEFAULT 0,
                        sentAtMs INTEGER NOT NULL,
                        cloudSynced INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_conversationId ON chat_messages(conversationId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_groupId ON chat_messages(groupId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_chat_messages_sentAtMs ON chat_messages(sentAtMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS emergency_groups (
                        groupId TEXT NOT NULL PRIMARY KEY,
                        groupName TEXT NOT NULL,
                        createdByDeviceId TEXT NOT NULL,
                        memberIdsCsv TEXT NOT NULL,
                        lastMessagePreview TEXT NOT NULL DEFAULT '',
                        lastActivityMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS media_transfers (
                        mediaId TEXT NOT NULL PRIMARY KEY,
                        parentMessageId TEXT NOT NULL,
                        mediaKind TEXT NOT NULL,
                        mimeType TEXT NOT NULL,
                        localPath TEXT NOT NULL,
                        sha256 TEXT NOT NULL,
                        totalBytes INTEGER NOT NULL,
                        chunkSize INTEGER NOT NULL,
                        totalChunks INTEGER NOT NULL,
                        receivedChunksCsv TEXT NOT NULL DEFAULT '',
                        durationSec INTEGER NOT NULL DEFAULT 0,
                        status TEXT NOT NULL DEFAULT 'PENDING',
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS device_heartbeats (
                        deviceId TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        senderTag TEXT NOT NULL,
                        rssi INTEGER,
                        lastLat REAL,
                        lastLng REAL,
                        accuracyMeters REAL,
                        batteryPercent INTEGER,
                        disasterModeActive INTEGER NOT NULL DEFAULT 0,
                        reachabilityStatus TEXT NOT NULL DEFAULT 'ONLINE',
                        safetyStatus TEXT NOT NULL DEFAULT 'UNKNOWN',
                        lastSeenMs INTEGER NOT NULL,
                        lastCommsMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS emergency_cards (
                        deviceId TEXT NOT NULL PRIMARY KEY,
                        bloodGroup TEXT NOT NULL DEFAULT '',
                        medicalConditions TEXT NOT NULL DEFAULT '',
                        emergencyContact TEXT NOT NULL DEFAULT '',
                        specialAssistance TEXT NOT NULL DEFAULT '',
                        preferredLanguage TEXT NOT NULL DEFAULT 'en',
                        shareConsent INTEGER NOT NULL DEFAULT 0,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS location_history (
                        rowId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        deviceId TEXT NOT NULL,
                        lat REAL NOT NULL,
                        lng REAL NOT NULL,
                        accuracyMeters REAL,
                        altitude REAL,
                        isLastKnown INTEGER NOT NULL DEFAULT 0,
                        recordedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: ResQNetDatabase? = null

        fun getInstance(context: Context): ResQNetDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQNetDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
    }
}
