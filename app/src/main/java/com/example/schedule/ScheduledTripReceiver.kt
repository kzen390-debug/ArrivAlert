package com.example.schedule

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.ArrivAlarmApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.ScheduledTripEntity
import com.example.data.model.DestinationTarget
import com.example.data.model.formatRadius
import com.example.service.LocationUpdatesService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScheduledTripReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TRIGGER_SCHEDULED_TRIP) return
        val scheduleId = intent.getLongExtra(EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? ArrivAlarmApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val scheduleRepo = app.container.scheduleRepository
                val trip = scheduleRepo.getById(scheduleId) ?: return@launch
                if (!trip.isEnabled) return@launch

                val target = DestinationTarget(
                    name = trip.destinationName,
                    address = trip.address,
                    latitude = trip.latitude,
                    longitude = trip.longitude,
                    radiusMeters = trip.radiusMeters,
                    savedDestinationId = trip.savedDestinationId
                )

                val hasLocation = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

                var armedAutomatically = false
                if (trip.autoArmTracking && hasLocation) {
                    val startResult = app.container.tripTrackingRepository.startTracking(context, target)
                    armedAutomatically = startResult.isSuccess
                }

                if (!armedAutomatically) {
                    postScheduledTripNotification(context, trip)
                }

                if (trip.daysOfWeekBitmask == ScheduleDays.ONE_TIME) {
                    scheduleRepo.setEnabled(trip.id, false)
                } else {
                    app.container.tripScheduleManager.scheduleTrip(trip)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postScheduledTripNotification(context: Context, trip: ScheduledTripEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_SCHEDULE_ID,
                context.getString(R.string.notif_schedule_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_schedule_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            (91_000 + (trip.id % 1000L).toInt()),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val armServiceIntent = Intent(context, LocationUpdatesService::class.java).apply {
            action = LocationUpdatesService.ACTION_START
            putExtra(LocationUpdatesService.EXTRA_NAME, trip.destinationName)
            putExtra(LocationUpdatesService.EXTRA_ADDRESS, trip.address)
            putExtra(LocationUpdatesService.EXTRA_LAT, trip.latitude)
            putExtra(LocationUpdatesService.EXTRA_LNG, trip.longitude)
            putExtra(LocationUpdatesService.EXTRA_RADIUS, trip.radiusMeters)
            trip.savedDestinationId?.let { putExtra(LocationUpdatesService.EXTRA_SAVED_ID, it) }
        }
        val armPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                context,
                (92_000 + (trip.id % 1000L).toInt()),
                armServiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                context,
                (92_000 + (trip.id % 1000L).toInt()),
                armServiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val title = trip.label.ifBlank { trip.destinationName }
        val body = "Time to go to ${trip.destinationName} (${formatRadius(trip.radiusMeters)} radius). Tap to arm your arrival alarm."

        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, context.getString(R.string.arm_now), armPending)
            .build()

        manager.notify(4200 + (trip.id % 500L).toInt(), notification)
    }

    companion object {
        const val ACTION_TRIGGER_SCHEDULED_TRIP = "com.example.action.TRIGGER_SCHEDULED_TRIP"
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
        private const val CHANNEL_SCHEDULE_ID = "scheduled_trip_channel"
    }
}
