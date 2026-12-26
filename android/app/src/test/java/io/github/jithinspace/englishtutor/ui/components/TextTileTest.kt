package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsAtMost
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A tile with text only is one compact line: the label and the circle sit side by side, centred. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TextTileTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a text-only tile is a compact row`() {
        compose.setContent { ChoiceTile(selected = true, onClick = {}, label = "10 minutes") }

        // 56 dp for the row plus the 2 dp border on each side (the old tile with a picture gap was 80 dp or more).
        compose.onNodeWithText("10 minutes").assertHeightIsAtLeast(56.dp).assertHeightIsAtMost(61.dp)
    }
}
