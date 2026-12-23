package io.github.jithinspace.englishtutor.ui.components

import io.github.jithinspace.englishtutor.data.settings.TalkMode
import org.junit.Assert.assertEquals
import org.junit.Test

class TalkLabelTest {
    @Test
    fun `idle, thinking and speaking say hold to talk`() {
        listOf(OrbState.Idle, OrbState.Thinking, OrbState.Speaking).forEach {
            assertEquals(TalkLabel.HoldToTalk, talkLabel(it, tapMode = false))
            assertEquals(TalkLabel.HoldToTalk, talkLabel(it, tapMode = true))
        }
    }

    @Test
    fun `listening says release to send for a hold and tap to send for a tap`() {
        assertEquals(TalkLabel.ReleaseToSend, talkLabel(OrbState.Listening, tapMode = false))
        assertEquals(TalkLabel.TapToSend, talkLabel(OrbState.Listening, tapMode = true))
    }

    @Test
    fun `the idle line follows the talk button choice`() {
        assertEquals(TalkLabel.TapOrHoldToTalk, talkLabel(OrbState.Idle, tapMode = false, talkMode = TalkMode.Both))
        assertEquals(TalkLabel.TapToTalk, talkLabel(OrbState.Idle, tapMode = false, talkMode = TalkMode.Tap))
        assertEquals(TalkLabel.HoldToTalk, talkLabel(OrbState.Idle, tapMode = false, talkMode = TalkMode.Hold))
    }
}
