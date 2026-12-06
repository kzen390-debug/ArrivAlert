package com.example.data.repository

import com.example.data.local.ScheduledTripDao
import com.example.data.local.ScheduledTripEntity
import com.example.schedule.TripScheduleManager
import kotlinx.coroutines.flow.Flow

class ScheduleRepository(
    private val scheduledTripDao: ScheduledTripDao,
    private val scheduleManager: TripScheduleManager
) {
    val scheduledTrips: Flow<List<ScheduledTripEntity>> = scheduledTripDao.observeAll()

    suspend fun getById(id: Long): ScheduledTripEntity? = scheduledTripDao.getById(id)

    suspend fun saveSchedule(entity: ScheduledTripEntity): Long {
        val id = scheduledTripDao.insert(entity)
        val saved = entity.copy(id = id)
        if (saved.isEnabled) {
            scheduleManager.scheduleTrip(saved)
        } else {
            scheduleManager.cancelTrip(id)
        }
        return id
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        scheduledTripDao.setEnabled(id, enabled)
        val updated = scheduledTripDao.getById(id) ?: return
        if (enabled) {
            scheduleManager.scheduleTrip(updated)
        } else {
            scheduleManager.cancelTrip(id)
        }
    }

    suspend fun deleteSchedule(id: Long) {
        scheduleManager.cancelTrip(id)
        scheduledTripDao.deleteById(id)
    }

    suspend fun rescheduleAllEnabled() {
        val enabledTrips = scheduledTripDao.getAllEnabled()
        scheduleManager.rescheduleAll(enabledTrips)
    }
}
