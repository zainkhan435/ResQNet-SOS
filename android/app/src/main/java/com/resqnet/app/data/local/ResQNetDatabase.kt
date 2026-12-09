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
    version = 2,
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

        @Volatile
        private var instance: ResQNetDatabase? = null

        fun getInstance(context: Context): ResQNetDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResQNetDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
