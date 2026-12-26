package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.R
import org.junit.Assert.assertEquals
import org.junit.Test

class TalkLabelTextTest {
    private val usual = R.string.talk_tap_or_hold

    @Test
    fun whileHerAnswerIsOnItsWayTheDimmedButtonSaysOneMoment() {
        val state = ConversationUiState(phase = Phase.Active, sendingSinceMillis = 1L)
        assertEquals(R.string.talk_wait, talkLabelText(state, usual))
    }

    @Test
    fun whenTheLearnerCanTalkTheUsualLabelStays() {
        assertEquals(usual, talkLabelText(ConversationUiState(phase = Phase.Active), usual))
    }

    @Test
    fun whileTheSessionStartsItSaysAlmostReady() {
        assertEquals(R.string.talk_almost_ready, talkLabelText(ConversationUiState(phase = Phase.Starting), usual))
    }
}
