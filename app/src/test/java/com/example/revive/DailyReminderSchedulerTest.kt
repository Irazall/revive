package com.example.revive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DailyReminderSchedulerTest {
    @Test
    fun doesNotNotifyIfTheAppWasOpenedToday() {
        assertFalse(DailyReminderScheduler.shouldNotify("2026-12-30", "2026-12-30"))
    }

    @Test
    fun notifiesIfTheAppWasNotOpenedToday() {
        assertTrue(DailyReminderScheduler.shouldNotify(null, "2026-12-30"))
        assertTrue(DailyReminderScheduler.shouldNotify("2026-12-29", "2026-12-30"))
    }

    @Test
    fun schedulesReminderForTodayWhenItIsBeforeFive() {
        val now = calendarAt(16, 59)
        val expected = calendarAt(17, 0).timeInMillis

        assertEquals(expected, DailyReminderScheduler.nextReminderTime(now))
    }

    @Test
    fun schedulesReminderForTomorrowWhenFiveHasPassed() {
        val now = calendarAt(17, 0)
        val expected = calendarAt(17, 0).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

        assertEquals(expected, DailyReminderScheduler.nextReminderTime(now))
    }

    private fun calendarAt(hour: Int, minute: Int): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.JUNE, 15, hour, minute, 0)
        }
}
