package com.example.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ScheduledTripEntity

class TripScheduleManager(private val context: Context) {

    fun canScheduleExactAlarms(): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleTrip(trip: ScheduledTripEntity) {
        if (!trip.isEnabled) {
            cancelTrip(trip.id)
            return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = ScheduleCalculator.computeNextTriggerMillis(
            hourOfDay = trip.hourOfDay,
            minute = trip.minute,
            daysOfWeekBitmask = trip.daysOfWeekBitmask
        )
        val pendingIntent = buildPendingIntent(trip.id)
        runCatching {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    fun cancelTrip(tripId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(tripId)
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun rescheduleAll(trips: List<ScheduledTripEntity>) {
        trips.forEach { trip ->
            if (trip.isEnabled) {
                scheduleTrip(trip)
            } else {
                cancelTrip(trip.id)
            }
        }
    }

    private fun buildPendingIntent(tripId: Long): PendingIntent {
        val intent = Intent(context, ScheduledTripReceiver::class.java).apply {
            action = ScheduledTripReceiver.ACTION_TRIGGER_SCHEDULED_TRIP
            putExtra(ScheduledTripReceiver.EXTRA_SCHEDULE_ID, tripId)
        }
        val requestCode = (REQUEST_CODE_BASE + (tripId % 100_000L).toInt())
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    companion object {
        private const val REQUEST_CODE_BASE = 72_000
    }
}
