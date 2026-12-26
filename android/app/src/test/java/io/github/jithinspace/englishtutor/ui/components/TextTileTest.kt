package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun `a text-only tile is one compact row with its label centred`() {
        compose.setContent { ChoiceTile(selected = true, onClick = {}, label = "10 minutes") }

        val tile = compose.onNodeWithText("10 minutes").assertHeightIsAtLeast(56.dp).getUnclippedBoundsInRoot()
        val label =
            compose.onNodeWithText("10 minutes", useUnmergedTree = true).getUnclippedBoundsInRoot()

        // The old tile put an empty picture gap above the label (80 dp and more).
        assertTrue("compact, not ${tile.height}", tile.height < 66.dp)
        val tileMiddle = (tile.top + tile.bottom) / 2
        val labelMiddle = (label.top + label.bottom) / 2
        assertEquals("the label is centred", tileMiddle.value, labelMiddle.value, 1f)
    }
}
