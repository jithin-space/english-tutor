package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTimerTest {
    @Test
    fun `counts up when the session has no set length`() {
        assertEquals(252L, timerSeconds(elapsedMillis = 252_900L, sessionMinutes = null))
    }

    @Test
    fun `counts down from the set length`() {
        assertEquals(600L, timerSeconds(elapsedMillis = 0L, sessionMinutes = 10))
        assertEquals(348L, timerSeconds(elapsedMillis = 252_900L, sessionMinutes = 10))
    }

    @Test
    fun `stops at zero after the set length`() {
        assertEquals(0L, timerSeconds(elapsedMillis = 5 * 60_000L + 30_000L, sessionMinutes = 5))
    }

    @Test
    fun `never goes below zero when the clock reads early`() {
        assertEquals(300L, timerSeconds(elapsedMillis = -1_000L, sessionMinutes = 5))
    }
}
