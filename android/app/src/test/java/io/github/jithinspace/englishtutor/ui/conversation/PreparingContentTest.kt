package io.github.jithinspace.englishtutor.ui.conversation

import android.provider.Settings
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The page that waits for the summary: kind words by rule, the numbers, the saved line and the way out. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreparingContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun noAnimations() {
        // "Reduce motion": the loader and the ring stand still, so the test clock is never kept busy.
        val app = RuntimeEnvironment.getApplication()
        Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    private fun talk(
        turns: List<String>,
        elapsedMinutes: Double = 8.0,
        slow: Boolean = false,
        long: Boolean = false,
    ) = ConversationUiState(
        messages = turns.mapIndexed { index, text -> ChatMessage.Learner(index.toLong(), text, emptyList()) },
        minutes = 10,
        frozenElapsedMillis = (elapsedMinutes * 60_000).toLong(),
        summarySlow = slow,
        summaryLong = long,
    )

    private fun show(state: ConversationUiState) {
        compose.setContent {
            EnglishTutorTheme { PreparingContent(state, name = "Asha", onRetry = {}, onHome = {}) }
        }
    }

    @Test
    fun `a whole session shows the praise, the figures and the saved line`() {
        show(talk(listOf("one two", "three four five", "six")))

        compose.onNodeWithText("Well done, Asha").assertExists()
        compose.onNodeWithText("You talked for the whole session.").assertExists()
        // The card is one spoken line for TalkBack: the time and the words counted from the learner's own lines.
        compose.onNode(hasContentDescription("8 min 0 s of practice, 6 words said")).assertExists()
        compose.onNodeWithText("Your talk is saved").assertExists()
        compose.onNodeWithText("Lily is writing your summary").assertExists()
    }

    @Test
    fun `a short talk is thanked, not praised for a whole session`() {
        show(talk(listOf("hello there", "yes"), elapsedMinutes = 9.0))

        compose.onNodeWithText("Thanks for practising").assertExists()
        compose.onNodeWithText("A short one today. Every bit helps.").assertExists()
    }

    @Test
    fun `no speech means no praise and no numbers`() {
        show(talk(emptyList()))

        compose.onNodeWithText("Your talk is saved").assertDoesNotExist()
        compose.onNodeWithText("Lily is writing your summary").assertExists()
    }

    @Test
    fun `a slow short talk asks to wait here and offers no way out`() {
        show(talk(listOf("hello there"), slow = true))

        compose.onNodeWithText("Taking longer than usual.").assertExists()
        compose.onNodeWithText("Go to Home").assertDoesNotExist()
    }

    @Test
    fun `after 90 seconds a short talk gets a way out with a warning`() {
        show(talk(listOf("hello there"), slow = true, long = true))

        compose.onNodeWithText("Your summary may be lost if you leave.").assertExists()
        compose.onNodeWithText("Go to Home").assertExists()
    }

    @Test
    fun `a slow normal talk keeps Go to Home`() {
        show(talk(listOf("a b", "c d", "e f"), slow = true))

        compose.onNodeWithText("Your summary will be in Progress when it is ready.").assertExists()
        compose.onNodeWithText("Go to Home").assertExists()
    }
}
