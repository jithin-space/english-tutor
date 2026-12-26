package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.test.assertHeightIsEqualTo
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

        compose.onNodeWithText("10 minutes").assertHeightIsEqualTo(56.dp)
    }
}
