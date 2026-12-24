package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The window of tiles (choosers spec, #317): choosing reports the value, choosing again can clear it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChoiceSheetRowTest {
    @get:Rule
    val compose = createComposeRule()

    private val options = listOf(5 to "5 min", 10 to "10 min", 15 to "15 min")
    private val chosen = mutableListOf<Int?>()

    private fun show(
        selected: Int?,
        clearable: Boolean = false,
    ) {
        compose.setContent {
            ChoiceTiles(
                label = "Daily target",
                options = options,
                selected = selected,
                clearable = clearable,
                onChosen = { chosen += it },
            )
        }
    }

    @Test
    fun `every option is a tile`() {
        show(selected = 10)

        compose.onNodeWithText("Daily target").assertExists()
        compose.onNodeWithText("5 min").assertExists()
        compose.onNodeWithText("10 min").assertExists()
        compose.onNodeWithText("15 min").assertExists()
    }

    @Test
    fun `choosing an option reports it`() {
        show(selected = null)

        compose.onNodeWithText("15 min").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf<Int?>(15), chosen)
    }

    @Test
    fun `choosing the chosen one again clears it when it can be cleared`() {
        show(selected = 10, clearable = true)

        compose.onNodeWithText("10 min").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf<Int?>(null), chosen)
    }

    @Test
    fun `choosing the chosen one again keeps it when it cannot be cleared`() {
        show(selected = 10)

        compose.onNodeWithText("10 min").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals(listOf<Int?>(10), chosen)
    }
}
