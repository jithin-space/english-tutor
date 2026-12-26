package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TutorHeardTest {
    private fun playing(
        text: String,
        liveText: String? = null,
    ) = ConversationUiState(
        messages = listOf(ChatMessage.Tutor(id = 1, text = text, audio = null)),
        playingMessageId = 1,
        liveText = liveText,
    )

    @Test
    fun anEarlyReplyIsNotHeardBeforeItsFirstSentenceStarts() {
        assertFalse(playing(text = "").tutorHeard)
    }

    @Test
    fun itIsHeardWhenItsFirstSentenceHasStarted() {
        assertTrue(playing(text = "", liveText = "Hello, I am Maya.").tutorHeard)
    }

    @Test
    fun aReplayOfAMessageWithTextIsHeardAtOnce() {
        assertTrue(playing(text = "Hello, I am Maya.").tutorHeard)
    }

    @Test
    fun nothingPlayingIsNotHeard() {
        assertFalse(ConversationUiState().tutorHeard)
    }
}
