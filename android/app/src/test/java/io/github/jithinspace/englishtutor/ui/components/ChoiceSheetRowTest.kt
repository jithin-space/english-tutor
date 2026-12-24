package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One row, a window of tiles (choosers spec, #317): the value shows, choosing reports it, choosing again can clear. */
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
            ChoiceSheetRow(
                label = "Daily target",
                options = options,
                selected = selected,
                onSelect = { chosen += it },
                clearable = clearable,
            )
        }
    }

    @Test
    fun `the chosen value shows on the row`() {
        show(selected = 10)

        compose.onNodeWithText("10 min").assertExists()
    }

    @Test
    fun `nothing chosen shows no value`() {
        show(selected = null)

        compose.onNodeWithText("5 min").assertDoesNotExist()
    }

    @Test
    fun `choosing an option reports it`() {
        show(selected = null)

        compose.onNodeWithText("Daily target").performClick()
        compose.onNodeWithText("15 min").performClick()

        assertEquals(listOf<Int?>(15), chosen)
    }

    @Test
    fun `choosing the chosen one again clears it when it can be cleared`() {
        show(selected = 10, clearable = true)

        compose.onNodeWithText("Daily target").performClick()
        compose.onAllNodesWithText("10 min").onLast().performClick()

        assertEquals(listOf<Int?>(null), chosen)
    }
}
