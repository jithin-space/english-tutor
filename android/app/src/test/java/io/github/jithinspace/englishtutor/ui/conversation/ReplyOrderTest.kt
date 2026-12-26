package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Her reply has a place of its own: never above the words it answers, never old text under new words. */
class ReplyOrderTest {
    private val oldQuestion = ChatMessage.Tutor(1, "Tell me about your stand-up.", null)
    private val words = ChatMessage.Learner(2, "I ask the AI tool to cross-check.", emptyList())
    private val reply = ChatMessage.Tutor(3, "Nice, that sounds smart.", null)

    @Test
    fun `nothing awaited shows her text`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words, reply))

        assertEquals(MayaSlot.Text, mayaSlot(state))
    }

    @Test
    fun `an early reply with new words holds her place and shows no old text`() {
        // Her sound plays (id 3), her text is not here: the last tutor message is still the old question.
        val state =
            ConversationUiState(
                messages = listOf(oldQuestion, words),
                sendingSinceMillis = 1L,
                playingMessageId = 3,
            )

        assertEquals(MayaSlot.Held, mayaSlot(state))
    }

    @Test
    fun `while her sentences are said the text shows`() {
        val state =
            ConversationUiState(
                messages = listOf(oldQuestion, words),
                sendingSinceMillis = 1L,
                playingMessageId = 3,
                liveText = "Nice, that",
            )

        assertEquals(MayaSlot.Text, mayaSlot(state))
    }

    @Test
    fun `a turn sent without new words yet keeps the old turn and holds her next place under it`() {
        val state = ConversationUiState(messages = listOf(oldQuestion, words, reply), sendingSinceMillis = 1L)

        assertEquals(MayaSlot.HeldBelow, mayaSlot(state))
    }
}
