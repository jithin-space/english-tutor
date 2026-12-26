package io.github.jithinspace.englishtutor.ui.connect

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** After "too many tries" the line above says how long to wait; the button text itself never counts down. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JoinWaitTextTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the wait is a line, not a button text`() {
        val state = ConnectUiState(status = JoinStatus.Failed(JoinProblem.TooManyTries), cooldownSeconds = 83)
        compose.setContent { EnglishTutorTheme { JoinBanner(state) } }

        compose.onNodeWithText("You can try again in 1:23").assertExists()
    }
}
