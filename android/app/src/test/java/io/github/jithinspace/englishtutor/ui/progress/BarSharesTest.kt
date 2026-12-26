package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.data.PracticeDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BarSharesTest {
    private fun day(
        sessions: Int,
        minutes: Double,
    ) = PracticeDay(LocalDate.of(2026, 12, 26), sessions, minutes)

    @Test
    fun `the busiest day is full height and a day without practice has no bar`() {
        val shares = barShares(listOf(day(0, 0.0), day(1, 5.0), day(1, 10.0)))

        assertEquals(0f, shares[0], 0f)
        assertEquals(0.5f, shares[1], 0.001f)
        assertEquals(1f, shares[2], 0f)
    }

    @Test
    fun `a practised day is never thinner than a stub`() {
        val shares = barShares(listOf(day(1, 0.2), day(1, 15.0)))

        assertTrue(shares[0] > 0f)
        assertTrue(shares[0] >= shares[1] * 0f + 0.18f)
    }

    @Test
    fun `a week with no minutes at all draws no bars`() {
        assertEquals(listOf(0f, 0f), barShares(listOf(day(0, 0.0), day(0, 0.0))))
    }
}
