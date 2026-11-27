package com.example.data.repository

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.alarm.AlarmMediaController
import com.example.data.model.ActiveTripState
import com.example.data.model.DestinationTarget
import com.example.service.LocationUpdatesService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TripTrackingRepository(
    private val alarmMediaController: AlarmMediaController
) {

    private val _tripState = MutableStateFlow<ActiveTripState>(ActiveTripState.Idle)
    val tripState: StateFlow<ActiveTripState> = _tripState.asStateFlow()

    @Volatile
    private var isServiceRunning: Boolean = false

    fun setServiceRunning(running: Boolean) {
        isServiceRunning = running
    }

    fun updateState(newState: ActiveTripState) {
        _tripState.value = newState
    }

    fun startTracking(context: Context, target: DestinationTarget): Result<Unit> {
        val intent = Intent(context, LocationUpdatesService::class.java).apply {
            action = LocationUpdatesService.ACTION_START
            putExtra(LocationUpdatesService.EXTRA_NAME, target.name)
            putExtra(LocationUpdatesService.EXTRA_ADDRESS, target.address)
            putExtra(LocationUpdatesService.EXTRA_LAT, target.latitude)
            putExtra(LocationUpdatesService.EXTRA_LNG, target.longitude)
            putExtra(LocationUpdatesService.EXTRA_RADIUS, target.radiusMeters)
            target.savedDestinationId?.let {
                putExtra(LocationUpdatesService.EXTRA_SAVED_ID, it)
            }
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure {
            isServiceRunning = false
            alarmMediaController.stopAlarm()
            _tripState.value = ActiveTripState.Idle
        }
    }

    fun stopTracking(context: Context) {
        sendControlActionOrReset(context, LocationUpdatesService.ACTION_STOP)
    }

    fun snoozeAlarm(context: Context) {
        if (!isServiceRunning) {
            alarmMediaController.stopAlarm()
            _tripState.value = ActiveTripState.Idle
            return
        }
        val intent = Intent(context, LocationUpdatesService::class.java).apply {
            action = LocationUpdatesService.ACTION_SNOOZE
        }
        runCatching {
            context.startService(intent)
        }.onFailure {
            alarmMediaController.stopAlarm()
            _tripState.value = ActiveTripState.Idle
        }
    }

    fun dismissAlarm(context: Context) {
        sendControlActionOrReset(context, LocationUpdatesService.ACTION_DISMISS)
    }

    private fun sendControlActionOrReset(context: Context, actionName: String) {
        if (!isServiceRunning) {
            alarmMediaController.stopAlarm()
            _tripState.value = ActiveTripState.Idle
            return
        }
        val intent = Intent(context, LocationUpdatesService::class.java).apply {
            action = actionName
        }
        runCatching {
            context.startService(intent)
        }.onFailure {
            isServiceRunning = false
            alarmMediaController.stopAlarm()
            _tripState.value = ActiveTripState.Idle
        }
    }
}
