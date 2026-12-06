package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_destinations")
data class SavedDestinationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val defaultRadiusMeters: Int,
    val isPinned: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastUsedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "trip_alarm_logs")
data class TripAlarmLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val destinationName: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val armedAtMillis: Long,
    val completedAtMillis: Long,
    val outcome: String
)

@Entity(tableName = "scheduled_trips")
data class ScheduledTripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val destinationName: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val hourOfDay: Int,
    val minute: Int,
    val daysOfWeekBitmask: Int,
    val autoArmTracking: Boolean = true,
    val isEnabled: Boolean = true,
    val savedDestinationId: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_places")
data class CachedPlaceEntity(
    @PrimaryKey val placeKey: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val cachedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_routes")
data class CachedRouteEntity(
    @PrimaryKey val routeKey: String,
    val originLat: Double,
    val originLng: Double,
    val destLat: Double,
    val destLng: Double,
    val profileName: String,
    val distanceMeters: Float,
    val durationSeconds: Long,
    val pointsJson: String,
    val stepsJson: String,
    val cachedAtMillis: Long = System.currentTimeMillis()
)
