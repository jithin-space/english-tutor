package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "End this session?" (#293): one question, two answers, no Undo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EndQuestionTest {
    @get:Rule
    val compose = createComposeRule()

    private var ended = 0
    private var kept = 0

    private fun show() {
        compose.setContent { EndQuestion(onEnd = { ended++ }, onKeepTalking = { kept++ }) }
    }

    @Test
    fun `the question and both answers are shown`() {
        show()

        compose.onNodeWithText("End this session?").assertExists()
        compose.onNodeWithText("End and see summary").assertExists()
        compose.onNodeWithText("Keep talking").assertExists()
    }

    @Test
    fun `end and see summary ends the session`() {
        show()

        compose.onNodeWithText("End and see summary").performClick()

        assertEquals(1, ended)
        assertEquals(0, kept)
    }

    @Test
    fun `keep talking changes nothing`() {
        show()

        compose.onNodeWithText("Keep talking").performClick()

        assertEquals(0, ended)
        assertEquals(1, kept)
    }
}
