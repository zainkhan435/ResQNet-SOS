package com.resqnet.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [SosEntity::class, PeerEventEntity::class],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ResQNetDatabase : RoomDatabase() {
    abstract fun sosDao(): SosDao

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

        @Volatile
        private var instance: ResQNetDatabase? = null

        fun getInstance(context: Context): ResQNetDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQNetDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
