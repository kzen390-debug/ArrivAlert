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
