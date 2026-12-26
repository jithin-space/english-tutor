package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The top bar while a talk loads and once it has started: the quiet timer and the round "Leave" button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PracticeTopTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `before her first words the timer shows the chosen length quietly and says nothing to TalkBack`() {
        compose.setContent { SessionTimer(ConversationUiState(phase = Phase.Starting, minutes = 5)) }

        compose.onNodeWithTag(TIMER_TAG, useUnmergedTree = true).assertExists()
        // The counting timer carries a spoken description; the quiet one has none.
        compose.onNode(hasContentDescription("minutes", substring = true), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `once the talk has started the same place counts and is described`() {
        val started =
            ConversationUiState(phase = Phase.Active, minutes = 5, timerStartMillis = monotonicMillis())
        compose.setContent { SessionTimer(started) }

        compose.onNodeWithTag(TIMER_TAG, useUnmergedTree = true).assertExists()
        compose.onNode(hasContentDescription("minutes", substring = true), useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the full length counts as 5 minutes before she speaks`() {
        assertEquals(300L, timerSeconds(0, 5))
    }

    @Test
    fun `no length known yet shows no timer at all`() {
        compose.setContent { SessionTimer(ConversationUiState(phase = Phase.Starting)) }

        compose.onNodeWithTag(TIMER_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `the close button is called Leave, not Cancel, and leaves with one tap`() {
        var left = 0
        compose.setContent { CancelStartButton(onClick = { left++ }) }

        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithContentDescription("Leave").performClick()

        assertEquals(1, left)
    }
}
