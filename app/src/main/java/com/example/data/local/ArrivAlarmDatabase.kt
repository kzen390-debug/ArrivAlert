package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SavedDestinationEntity::class,
        TripAlarmLogEntity::class,
        ScheduledTripEntity::class,
        CachedPlaceEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ArrivAlarmDatabase : RoomDatabase() {
    abstract fun savedDestinationDao(): SavedDestinationDao
    abstract fun tripAlarmLogDao(): TripAlarmLogDao
    abstract fun scheduledTripDao(): ScheduledTripDao
    abstract fun cachedPlaceDao(): CachedPlaceDao

    companion object {
        @Volatile
        private var INSTANCE: ArrivAlarmDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_trips` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `label` TEXT NOT NULL,
                        `destinationName` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `radiusMeters` INTEGER NOT NULL,
                        `hourOfDay` INTEGER NOT NULL,
                        `minute` INTEGER NOT NULL,
                        `daysOfWeekBitmask` INTEGER NOT NULL,
                        `autoArmTracking` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `savedDestinationId` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_places` (
                        `placeKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `cachedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`placeKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): ArrivAlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArrivAlarmDatabase::class.java,
                    "arrivalarm.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
