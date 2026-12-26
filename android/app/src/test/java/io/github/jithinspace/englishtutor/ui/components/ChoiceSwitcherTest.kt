package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The switcher has no tick; TalkBack hears "Intermediate, selected, 2 of 3". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChoiceSwitcherTest {
    @get:Rule
    val compose = createComposeRule()

    private val levels = listOf("Beginner", "Intermediate", "Advanced")

    @Test
    fun `the chosen part says it is selected and its place`() {
        compose.setContent { ChoiceSwitcher(levels, selected = 1, onSelect = {}) }

        compose.onNodeWithText("Intermediate").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "selected, 2 of 3"),
        )
        compose.onNodeWithText("Beginner").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 of 3"),
        )
    }

    @Test
    fun `a tap on a part selects it`() {
        var chosen = -1
        compose.setContent { ChoiceSwitcher(levels, selected = 0, onSelect = { chosen = it }) }

        compose.onNodeWithText("Advanced").performClick()

        assertEquals(2, chosen)
    }
}
