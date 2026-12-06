package com.example.schedule

import java.util.Calendar
import java.util.Locale

object ScheduleDays {
    const val MON = 1 shl 0
    const val TUE = 1 shl 1
    const val WED = 1 shl 2
    const val THU = 1 shl 3
    const val FRI = 1 shl 4
    const val SAT = 1 shl 5
    const val SUN = 1 shl 6

    const val WEEKDAYS = MON or TUE or WED or THU or FRI
    const val WEEKENDS = SAT or SUN
    const val EVERY_DAY = WEEKDAYS or WEEKENDS
    const val ONE_TIME = 0

    val ORDERED_BITS = listOf(MON, TUE, WED, THU, FRI, SAT, SUN)
    val SHORT_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")
    val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun calendarDayToBit(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> MON
        Calendar.TUESDAY -> TUE
        Calendar.WEDNESDAY -> WED
        Calendar.THURSDAY -> THU
        Calendar.FRIDAY -> FRI
        Calendar.SATURDAY -> SAT
        Calendar.SUNDAY -> SUN
        else -> 0
    }

    fun formatDaysSummary(bitmask: Int): String = when (bitmask) {
        ONE_TIME -> "One-time"
        EVERY_DAY -> "Every day"
        WEEKDAYS -> "Weekdays"
        WEEKENDS -> "Weekends"
        else -> ORDERED_BITS.mapIndexedNotNull { idx, bit ->
            if ((bitmask and bit) != 0) DAY_NAMES[idx] else null
        }.joinToString(", ").ifEmpty { "One-time" }
    }
}

object ScheduleCalculator {

    fun computeNextTriggerMillis(
        hourOfDay: Int,
        minute: Int,
        daysOfWeekBitmask: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val clampedHour = hourOfDay.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, clampedHour)
            set(Calendar.MINUTE, clampedMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (daysOfWeekBitmask == ScheduleDays.ONE_TIME) {
            if (candidate.timeInMillis <= nowMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (dayOffset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dayBit = ScheduleDays.calendarDayToBit(check.get(Calendar.DAY_OF_WEEK))
            if ((daysOfWeekBitmask and dayBit) != 0 && check.timeInMillis > nowMillis) {
                return check.timeInMillis
            }
        }

        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    fun formatTime24h(hourOfDay: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hourOfDay.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun formatRelativeCountdown(triggerMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMillis = (triggerMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diffMillis / 60_000L)
        return when {
            totalMinutes < 1L -> "Starting in <1 min"
            totalMinutes < 60L -> "In ${totalMinutes}m"
            totalMinutes < 24L * 60L -> {
                val hours = totalMinutes / 60L
                val mins = totalMinutes % 60L
                if (mins == 0L) "In ${hours}h" else "In ${hours}h ${mins}m"
            }
            else -> {
                val days = totalMinutes / (24L * 60L)
                val hours = (totalMinutes % (24L * 60L)) / 60L
                if (hours == 0L) "In ${days}d" else "In ${days}d ${hours}h"
            }
        }
    }
}
