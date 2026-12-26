package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbers and kind words of the page that waits for the summary. */
class TalkFiguresTest {
    private fun said(vararg lines: String) =
        lines.mapIndexed { index, text -> ChatMessage.Learner(index.toLong(), text, emptyList()) }

    private fun talk(
        turns: List<String>,
        minutes: Int? = 10,
        elapsedMinutes: Double = 3.0,
        resumed: Boolean = false,
    ) = ConversationUiState(
        messages = said(*turns.toTypedArray()),
        minutes = minutes,
        frozenElapsedMillis = (elapsedMinutes * 60_000).toLong(),
        resumed = resumed,
    )

    @Test
    fun `words are counted in the learner's own lines`() {
        val state = talk(listOf("I went to the office", "  yesterday  "))

        assertEquals(6, state.learnerWords)
    }

    @Test
    fun `a talk that continues an earlier one shows no word figure`() {
        assertNull(talk(listOf("hello there"), resumed = true).learnerWords)
    }

    @Test
    fun `most of the chosen length earns the whole-session line`() {
        assertEquals(Praise.WholeSession, praiseOf(talk(listOf("a", "b", "c"), minutes = 10, elapsedMinutes = 8.0)))
        assertEquals(Praise.WellDone, praiseOf(talk(listOf("a", "b", "c"), minutes = 10, elapsedMinutes = 7.9)))
    }

    @Test
    fun `a whole-session line needs at least three turns`() {
        assertEquals(Praise.Short, praiseOf(talk(listOf("a", "b"), minutes = 10, elapsedMinutes = 9.0)))
    }

    @Test
    fun `under three turns is a short talk and no speech is no praise`() {
        assertEquals(Praise.Short, praiseOf(talk(listOf("a", "b"))))
        assertEquals(Praise.None, praiseOf(talk(emptyList())))
    }
}
