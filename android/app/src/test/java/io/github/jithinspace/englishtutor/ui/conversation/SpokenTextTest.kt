package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenTextTest {
    private val reply = "That sounds lovely. Where did you stay? Tell me more!"

    @Test
    fun `sentences are found by position`() {
        assertEquals("That sounds lovely.", sentenceAt(reply, 0))
        assertEquals("Where did you stay?", sentenceAt(reply, 1))
        assertEquals("Tell me more!", sentenceAt(reply, 2))
    }

    @Test
    fun `a missing sentence or an empty reply gives null`() {
        assertNull(sentenceAt(reply, 3))
        assertNull(sentenceAt("", 0))
        assertNull(sentenceAt("   ", 0))
    }
}
