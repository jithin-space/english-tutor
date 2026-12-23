package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionMinutesTest {
    @Test
    fun `a session counts whole minutes, at least one`() {
        assertEquals(1, sessionMinutes(null))
        assertEquals(1, sessionMinutes(20_000L))
        assertEquals(1, sessionMinutes(60_000L))
        assertEquals(7, sessionMinutes(7 * 60_000L + 59_000L))
    }
}
