package com.example.data.repository

import com.example.data.local.SavedDestinationDao
import com.example.data.local.SavedDestinationEntity
import com.example.data.local.TripAlarmLogDao
import com.example.data.local.TripAlarmLogEntity
import com.example.data.model.DestinationTarget
import com.example.data.model.TripOutcome
import kotlinx.coroutines.flow.Flow

class DestinationRepository(
    private val savedDestinationDao: SavedDestinationDao,
    private val tripAlarmLogDao: TripAlarmLogDao
) {
    val savedDestinations: Flow<List<SavedDestinationEntity>> = savedDestinationDao.observeAll()
    val tripLogs: Flow<List<TripAlarmLogEntity>> = tripAlarmLogDao.observeRecentLogs()

    suspend fun saveDestination(
        name: String,
        address: String,
        latitude: Double,
        longitude: Double,
        defaultRadiusMeters: Int,
        isPinned: Boolean = false,
        existingId: Long? = null
    ): SavedDestinationEntity {
        val entity = SavedDestinationEntity(
            id = existingId ?: 0L,
            name = name.trim(),
            address = address.trim(),
            latitude = latitude,
            longitude = longitude,
            defaultRadiusMeters = defaultRadiusMeters,
            isPinned = isPinned,
            lastUsedAtMillis = System.currentTimeMillis()
        )
        val id = savedDestinationDao.insert(entity)
        return entity.copy(id = if (existingId != null && existingId > 0L) existingId else id)
    }

    suspend fun renameDestination(id: Long, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isNotBlank()) {
            savedDestinationDao.updateName(id, cleaned)
        }
    }

    suspend fun deleteDestination(id: Long) {
        savedDestinationDao.deleteById(id)
    }

    suspend fun setPinned(id: Long, isPinned: Boolean) {
        savedDestinationDao.updatePinned(id, isPinned)
    }

    suspend fun touchLastUsed(id: Long, radiusMeters: Int) {
        savedDestinationDao.touchLastUsed(id, System.currentTimeMillis(), radiusMeters)
    }

    suspend fun logTripOutcome(
        target: DestinationTarget,
        armedAtMillis: Long,
        outcome: TripOutcome
    ) {
        tripAlarmLogDao.insert(
            TripAlarmLogEntity(
                destinationName = target.name,
                address = target.address,
                latitude = target.latitude,
                longitude = target.longitude,
                radiusMeters = target.radiusMeters,
                armedAtMillis = armedAtMillis,
                completedAtMillis = System.currentTimeMillis(),
                outcome = outcome.name
            )
        )
    }

    suspend fun clearHistory() {
        tripAlarmLogDao.clearAll()
    }
}
