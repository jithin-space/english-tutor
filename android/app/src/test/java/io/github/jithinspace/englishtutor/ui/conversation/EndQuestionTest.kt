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

    private fun show(
        elapsedMillis: Long = 0L,
        turns: Int = MIN_TURNS_THAT_COUNT,
    ) {
        compose.setContent {
            EndQuestion(onEnd = { ended++ }, onKeepTalking = { kept++ }, elapsedMillis = elapsedMillis, turns = turns)
        }
    }

    @Test
    fun `the sheet says how long the learner talked`() {
        show(elapsedMillis = 168_000L)

        compose.onNodeWithText("You talked for 2 min 48 s.", substring = true).assertExists()
    }

    @Test
    fun `a very short talk asks the other way round, keep talking is the main button`() {
        show(turns = 1)

        compose.onNodeWithText("End this short talk?").assertExists()
        compose.onNodeWithText("You have said only 1 sentence.", substring = true).assertExists()
        compose.onNodeWithText("End anyway").performClick()

        assertEquals(1, ended)
        assertEquals(0, kept)
    }

    @Test
    fun `in a very short talk the main button keeps talking`() {
        show(turns = 2)

        compose.onNodeWithText("Keep talking").performClick()

        assertEquals(0, ended)
        assertEquals(1, kept)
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
