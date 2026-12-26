package io.github.jithinspace.englishtutor.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionLengthDefaultTest {
    @Test
    fun `a learner who has not chosen gets five minutes`() {
        assertEquals(5, SessionLength.DEFAULT_MINUTES)
    }
}
