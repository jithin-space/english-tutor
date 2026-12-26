package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.jithinspace.englishtutor.data.Correction
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One turn in a fixed order (Arjun's stages): what you said, the better way, then her reply. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PracticeTurnTest {
    @get:Rule
    val compose = createComposeRule()

    private val question = ChatMessage.Tutor(1, "Tell me about your stand-up.", null)
    private val words =
        ChatMessage.Learner(2, "I ask the AI tool.", listOf(Correction("ask", "will ask", "Use the future.")))
    private val reply = ChatMessage.Tutor(3, "Nice, that saves time. How will you decide?", null)

    private fun show(state: ConversationUiState) {
        compose.setContent {
            EnglishTutorTheme {
                PracticeTurn(state, words, onReplay = {}, onTryAgainStart = {}, listenFirst = false)
            }
        }
    }

    @Test
    fun `your words, the better way and her reply come in that order, in one text`() {
        show(ConversationUiState(messages = listOf(question, words, reply)))

        val you = compose.onNode(hasContentDescription("You: I ask the AI tool.")).getUnclippedBoundsInRoot()
        val card = compose.onNode(hasContentDescription("A better way: will ask, not ask")).getUnclippedBoundsInRoot()
        val maya = compose.onNodeWithText("Nice, that saves time. How will you decide?").getUnclippedBoundsInRoot()

        assertTrue("card under your words", you.bottom <= card.top)
        assertTrue("her reply under the card", card.bottom <= maya.top)
    }

    @Test
    fun `an early reply shows no old text where hers will be`() {
        show(
            ConversationUiState(
                messages = listOf(question, words),
                sendingSinceMillis = 1L,
                playingMessageId = 3,
            ),
        )

        compose.onNode(hasContentDescription("You: I ask the AI tool.")).assertIsDisplayed()
        compose.onNodeWithText("Tell me about your stand-up.").assertDoesNotExist()
    }

    @Test
    fun `a turn sent without new words keeps the old turn and does not draw a second YOU block`() {
        show(ConversationUiState(messages = listOf(question, words, reply), sendingSinceMillis = 1L))

        compose.onAllNodes(hasContentDescription("You: I ask the AI tool.")).assertCountEquals(1)
        compose.onNodeWithText("Nice, that saves time. How will you decide?").assertIsDisplayed()
    }
}
