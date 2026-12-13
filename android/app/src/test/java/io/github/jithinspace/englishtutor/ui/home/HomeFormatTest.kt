package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.PracticeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFormatTest {
    private fun stats(
        streak: Int = 0,
        days: Int = 0,
        total: Int = 0,
        minutes: Double = 0.0,
    ) = PracticeStats(
        currentStreakDays = streak,
        practisedToday = false,
        practiceDaysLast7 = days,
        minutesLast7 = minutes,
        totalSessions = total,
        last7Days = emptyList(),
    )

    @Test
    fun `week minutes are rounded to the nearest whole minute`() {
        assertEquals(38, weekMinutes(stats(minutes = 37.6)))
        assertEquals(37, weekMinutes(stats(minutes = 37.4)))
    }

    @Test
    fun `week minutes are zero for an old server and never negative`() {
        assertEquals(0, weekMinutes(stats()))
        assertEquals(0, weekMinutes(stats(minutes = -3.0)))
    }

    @Test
    fun `a streak of zero shows no streak even after past sessions`() {
        assertTrue(hasNoStreak(stats()))
        assertTrue(hasNoStreak(stats(days = 3, total = 9)))
    }

    @Test
    fun `a running streak is not shown as none`() {
        assertFalse(hasNoStreak(stats(streak = 2, days = 2, total = 2)))
    }
}
