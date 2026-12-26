package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The page while a session starts: one status line and a tip; no extra text from the quiet skeleton bars. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartSkeletonTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the start page says it is getting ready and still shows its tip`() {
        compose.setContent { EnglishTutorTheme { StartWaiting(slow = false, onTryAgain = {}) } }

        compose.onNodeWithText("Lily is getting ready").assertExists()
        compose.onNodeWithText("WHILE YOU WAIT", ignoreCase = true).assertExists()
    }

    @Test
    fun `a slow start offers Try again`() {
        compose.setContent { EnglishTutorTheme { StartWaiting(slow = true, onTryAgain = {}) } }

        compose.onNodeWithText("Try again").assertExists()
    }
}
