package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryFiguresTest {
    private val base = SessionSummary("s", emptyList(), emptyList(), emptyList())

    @Test
    fun `share becomes a whole percent and stays between 0 and 100`() {
        assertEquals(0, base.copy(learnerWordShare = 0f).sharePercent())
        assertEquals(50, base.copy(learnerWordShare = 0.5f).sharePercent())
        assertEquals(62, base.copy(learnerWordShare = 0.6217f).sharePercent())
        assertEquals(100, base.copy(learnerWordShare = 1f).sharePercent())
        assertEquals(100, base.copy(learnerWordShare = 1.4f).sharePercent())
        assertEquals(0, base.copy(learnerWordShare = -0.2f).sharePercent())
    }

    @Test
    fun `a session with no words has no speech to measure`() {
        assertFalse(base.hasSpeech)
        assertTrue(base.copy(learnerWords = 3).hasSpeech)
        assertTrue(base.copy(tutorWords = 3).hasSpeech)
    }

    @Test
    fun `lists show a few items until expanded`() {
        val items = listOf(1, 2, 3, 4, 5)
        assertEquals(listOf(1, 2, 3), items.shown(3, expanded = false))
        assertEquals(items, items.shown(3, expanded = true))
        assertEquals(emptyList<Int>(), emptyList<Int>().shown(3, expanded = false))
    }

    @Test
    fun `a focus title is the first three words`() {
        assertEquals("Past tense stories", shortTitle("Past tense stories and more"))
        assertEquals("Articles", shortTitle("  Articles "))
    }
}
