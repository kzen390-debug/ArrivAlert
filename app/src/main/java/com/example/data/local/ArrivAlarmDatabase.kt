package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedDestinationEntity::class, TripAlarmLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ArrivAlarmDatabase : RoomDatabase() {
    abstract fun savedDestinationDao(): SavedDestinationDao
    abstract fun tripAlarmLogDao(): TripAlarmLogDao

    companion object {
        @Volatile
        private var INSTANCE: ArrivAlarmDatabase? = null

        fun getInstance(context: Context): ArrivAlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArrivAlarmDatabase::class.java,
                    "arrivalarm.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
