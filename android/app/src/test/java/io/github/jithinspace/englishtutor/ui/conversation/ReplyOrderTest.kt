package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Her reply never sits above the words it answers, before or after its message arrives. */
class ReplyOrderTest {
    private val oldQuestion = ChatMessage.Tutor(1, "Tell me about your stand-up.", null)
    private val words = ChatMessage.Learner(2, "I ask the AI tool to cross-check.", emptyList())
    private val reply = ChatMessage.Tutor(3, "Nice, that sounds smart.", null)

    @Test
    fun `while the reply is being said its text is live and the words come first`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words), liveText = "Nice, that sounds")

        assertTrue(learnerWordsFirst(state, words, state.question))
    }

    @Test
    fun `once the reply message has arrived the words are still first`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words, reply), liveText = null)

        assertTrue(learnerWordsFirst(state, words, state.question))
    }

    @Test
    fun `the same order in the middle of the reply, with the message and the live text`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words, reply), liveText = "Nice, that")

        assertTrue(learnerWordsFirst(state, words, state.question))
    }

    @Test
    fun `words that come first in the list are first, without live text`() {
        val state = ConversationUiState(messages = listOf(words, oldQuestion), liveText = null)

        assertTrue(learnerWordsFirst(state, words, state.question))
    }

    @Test
    fun `words that come after the question in the list are not first, without live text`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words), liveText = null)

        assertFalse(learnerWordsFirst(state, words, oldQuestion))
    }
}
