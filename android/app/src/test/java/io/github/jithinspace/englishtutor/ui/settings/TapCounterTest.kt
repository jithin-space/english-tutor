package io.github.jithinspace.englishtutor.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapCounterTest {
    @Test
    fun `the seventh quick tap opens, the ones before do not`() {
        val counter = TapCounter()

        repeat(6) { assertFalse(counter.tap(it * 300L)) }
        assertTrue(counter.tap(6 * 300L))
    }

    @Test
    fun `a pause starts the count again`() {
        val counter = TapCounter()
        repeat(6) { counter.tap(it * 300L) }

        assertFalse(counter.tap(10_000L))
        repeat(5) { assertFalse(counter.tap(10_000L + (it + 1) * 300L)) }
        assertTrue(counter.tap(10_000L + 6 * 300L))
    }

    @Test
    fun `counts again from one after it opened`() {
        val counter = TapCounter()
        repeat(7) { counter.tap(it * 100L) }

        assertFalse(counter.tap(800L))
    }

    @Test
    fun `it says how many taps are left`() {
        val counter = TapCounter(required = 7)

        repeat(3) { counter.tap(it * 100L) }

        assertEquals(4, counter.tapsLeft)
    }
}
