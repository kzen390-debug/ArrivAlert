package com.example.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleCalculatorTest {

    @Test
    fun `one-time schedule later today triggers same day`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = ScheduleCalculator.computeNextTriggerMillis(
            hourOfDay = 8,
            minute = 30,
            daysOfWeekBitmask = ScheduleDays.ONE_TIME,
            nowMillis = now.timeInMillis
        )
        val expected = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 30)
        }
        assertEquals(expected.timeInMillis, next)
    }

    @Test
    fun `one-time schedule earlier than now rolls over to tomorrow`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 9, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = ScheduleCalculator.computeNextTriggerMillis(
            hourOfDay = 7,
            minute = 30,
            daysOfWeekBitmask = ScheduleDays.ONE_TIME,
            nowMillis = now.timeInMillis
        )
        val expected = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 7)
            set(Calendar.MINUTE, 30)
        }
        assertEquals(expected.timeInMillis, next)
    }

    @Test
    fun `weekday schedule on friday evening advances to monday morning`() {
        // 2026-12-11 is a Friday
        val fridayEvening = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 19, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = ScheduleCalculator.computeNextTriggerMillis(
            hourOfDay = 7,
            minute = 0,
            daysOfWeekBitmask = ScheduleDays.WEEKDAYS,
            nowMillis = fridayEvening.timeInMillis
        )
        val resultCal = Calendar.getInstance().apply { timeInMillis = next }
        assertEquals(Calendar.MONDAY, resultCal.get(Calendar.DAY_OF_WEEK))
        assertEquals(7, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, resultCal.get(Calendar.MINUTE))
        assertTrue(next > fridayEvening.timeInMillis)
    }

    @Test
    fun `day summaries and countdown formatting return readable labels`() {
        assertEquals("Weekdays", ScheduleDays.formatDaysSummary(ScheduleDays.WEEKDAYS))
        assertEquals("Weekends", ScheduleDays.formatDaysSummary(ScheduleDays.WEEKENDS))
        assertEquals("Every day", ScheduleDays.formatDaysSummary(ScheduleDays.EVERY_DAY))
        assertEquals("One-time", ScheduleDays.formatDaysSummary(ScheduleDays.ONE_TIME))
        assertEquals("Mon, Wed, Fri", ScheduleDays.formatDaysSummary(ScheduleDays.MON or ScheduleDays.WED or ScheduleDays.FRI))
        assertEquals("07:05", ScheduleCalculator.formatTime24h(7, 5))
        assertEquals("In 2h 15m", ScheduleCalculator.formatRelativeCountdown(135 * 60_000L, 0L))
    }
}
