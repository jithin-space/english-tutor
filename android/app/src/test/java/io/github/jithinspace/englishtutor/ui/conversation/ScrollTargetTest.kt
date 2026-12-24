package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollTargetTest {
    @Test
    fun `a session shows its newest line at the bottom`() {
        assertEquals(420, scrollTarget(inSession = true, maxValue = 420))
    }

    @Test
    fun `the Summary opens at the top, not where the conversation was scrolled`() {
        assertEquals(0, scrollTarget(inSession = false, maxValue = 420))
    }
}
