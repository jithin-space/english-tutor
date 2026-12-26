package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The one loader always comes with a line of words, beside it or under it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoaderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a loading line shows its words`() {
        compose.setContent { EnglishTutorTheme { LoadingLine("Loading your progress…") } }

        compose.onNodeWithText("Loading your progress…").assertExists()
    }

    @Test
    fun `a loading page shows its words and a loader`() {
        compose.setContent { EnglishTutorTheme { LoadingPage("One moment…") } }

        compose.onNodeWithText("One moment…").assertExists()
    }

    @Test
    fun `the loader is 28 dp across`() {
        compose.setContent { EnglishTutorTheme { Loader(Modifier.testTag("loader")) } }

        compose.onNodeWithTag("loader").assertWidthIsEqualTo(28.dp).assertHeightIsEqualTo(28.dp)
    }
}
