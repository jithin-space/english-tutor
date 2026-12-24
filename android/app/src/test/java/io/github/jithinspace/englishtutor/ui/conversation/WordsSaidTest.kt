package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.TurnResult
import org.junit.Assert.assertEquals
import org.junit.Test

/** The words ticked while Lily and the learner talk (#199). */
class WordsSaidTest {
    private fun turn(vararg words: String) = TurnResult("a", "b", emptyList(), null, wordsSaid = words.toList())

    @Test
    fun `words from each answer add up, in lower case`() {
        val state = ConversationUiState().withAction(turn("Reliable")).withAction(turn("schedule"))

        assertEquals(setOf("reliable", "schedule"), state.wordsSaid)
    }

    @Test
    fun `an answer with no words keeps what is ticked`() {
        val state = ConversationUiState(wordsSaid = setOf("reliable")).withAction(turn())

        assertEquals(setOf("reliable"), state.wordsSaid)
    }
}
