package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedDestinationDao {
    @Query("SELECT * FROM saved_destinations ORDER BY isPinned DESC, lastUsedAtMillis DESC")
    fun observeAll(): Flow<List<SavedDestinationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedDestinationEntity): Long

    @Query("DELETE FROM saved_destinations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE saved_destinations SET isPinned = :isPinned WHERE id = :id")
    suspend fun updatePinned(id: Long, isPinned: Boolean)

    @Query("UPDATE saved_destinations SET lastUsedAtMillis = :timestampMillis, defaultRadiusMeters = :radiusMeters WHERE id = :id")
    suspend fun touchLastUsed(id: Long, timestampMillis: Long, radiusMeters: Int)
}

@Dao
interface TripAlarmLogDao {
    @Query("SELECT * FROM trip_alarm_logs ORDER BY completedAtMillis DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<TripAlarmLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: TripAlarmLogEntity): Long

    @Query("DELETE FROM trip_alarm_logs")
    suspend fun clearAll()
}
