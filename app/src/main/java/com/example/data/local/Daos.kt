package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedDestinationDao {
    @Query("SELECT * FROM saved_destinations ORDER BY isPinned DESC, lastUsedAtMillis DESC")
    fun observeAll(): Flow<List<SavedDestinationEntity>>

    @Query("SELECT * FROM saved_destinations ORDER BY isPinned DESC, lastUsedAtMillis DESC")
    suspend fun getAll(): List<SavedDestinationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedDestinationEntity): Long

    @Query("DELETE FROM saved_destinations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE saved_destinations SET isPinned = :isPinned WHERE id = :id")
    suspend fun updatePinned(id: Long, isPinned: Boolean)

    @Query("UPDATE saved_destinations SET name = :name, lastUsedAtMillis = :timestampMillis WHERE id = :id")
    suspend fun updateName(id: Long, name: String, timestampMillis: Long = System.currentTimeMillis())

    @Query("UPDATE saved_destinations SET lastUsedAtMillis = :timestampMillis, defaultRadiusMeters = :radiusMeters WHERE id = :id")
    suspend fun touchLastUsed(id: Long, timestampMillis: Long, radiusMeters: Int)
}

@Dao
interface TripAlarmLogDao {
    @Query("SELECT * FROM trip_alarm_logs ORDER BY completedAtMillis DESC LIMIT 100")
    fun observeRecentLogs(): Flow<List<TripAlarmLogEntity>>

    @Query("SELECT * FROM trip_alarm_logs ORDER BY completedAtMillis DESC LIMIT 100")
    suspend fun getRecentLogs(): List<TripAlarmLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: TripAlarmLogEntity): Long

    @Query("DELETE FROM trip_alarm_logs")
    suspend fun clearAll()
}

@Dao
interface ScheduledTripDao {
    @Query("SELECT * FROM scheduled_trips ORDER BY isEnabled DESC, hourOfDay ASC, minute ASC")
    fun observeAll(): Flow<List<ScheduledTripEntity>>

    @Query("SELECT * FROM scheduled_trips WHERE isEnabled = 1")
    suspend fun getAllEnabled(): List<ScheduledTripEntity>

    @Query("SELECT * FROM scheduled_trips WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledTripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledTripEntity): Long

    @Update
    suspend fun update(entity: ScheduledTripEntity)

    @Query("UPDATE scheduled_trips SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun setEnabled(id: Long, isEnabled: Boolean)

    @Query("DELETE FROM scheduled_trips WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CachedPlaceDao {
    @Query("SELECT * FROM cached_places ORDER BY cachedAtMillis DESC LIMIT 2000")
    suspend fun getAllCached(): List<CachedPlaceEntity>

    @Query("SELECT COUNT(*) FROM cached_places")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<CachedPlaceEntity>)

    @Query("DELETE FROM cached_places WHERE placeKey NOT IN (SELECT placeKey FROM cached_places ORDER BY cachedAtMillis DESC LIMIT 2000)")
    suspend fun trimOldEntries()
}

@Dao
interface CachedRouteDao {
    @Query("SELECT * FROM cached_routes WHERE profileName = :profileName ORDER BY cachedAtMillis DESC LIMIT 50")
    suspend fun getByProfile(profileName: String): List<CachedRouteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: CachedRouteEntity)

    @Query("DELETE FROM cached_routes WHERE routeKey NOT IN (SELECT routeKey FROM cached_routes ORDER BY cachedAtMillis DESC LIMIT 50)")
    suspend fun trimOldEntries()
}
