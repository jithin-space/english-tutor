package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.jithinspace.englishtutor.data.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Summary's first view: time as m:ss, three equal cells, plain "Practise next" rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SummaryFirstViewTest {
    @get:Rule
    val compose = createComposeRule()

    private fun summary(
        words: Int = 140,
        share: Float = 0.62f,
    ) = SessionSummary(
        summary = "Nice work.",
        strengths = emptyList(),
        errors = emptyList(),
        focusNext = listOf("Add a reason after each answer.", "Use the past tense for stories."),
        focusTitles = listOf("Give reasons", "Past tense"),
        learnerWords = words,
        tutorWords = 90,
        learnerWordShare = share,
    )

    @Test
    fun `the time is shown as minutes and seconds`() {
        assertEquals("4:52", talkTime(292_000L, 5))
        assertEquals("0:07", talkTime(7_400L, 1))
        assertEquals("5:00", talkTime(null, 5))
    }

    @Test
    fun `the card shows time, words and the percent inside the ring`() {
        compose.setContent { NumbersCard(summary(), "4:52") }

        compose.onNodeWithText("4:52", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("140", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("62%", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("practice time", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("words you said", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("your share", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a talk without a word count has two cells`() {
        compose.setContent { NumbersCard(summary(words = 0), "4:52") }

        compose.onNodeWithText("words you said", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("your share", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `practise next lists at most two plain rows with their reasons`() {
        compose.setContent { Column { PractiseNextRows(summary()) } }

        compose.onNodeWithText("PRACTISE NEXT").assertExists()
        compose.onNodeWithText("Give reasons").assertExists()
        compose.onNodeWithText("Past tense").assertExists()
    }
}
