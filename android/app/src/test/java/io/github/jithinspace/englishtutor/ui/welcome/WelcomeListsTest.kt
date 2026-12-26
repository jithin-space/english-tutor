package io.github.jithinspace.englishtutor.ui.welcome

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The "why" and "work" steps as compact rows: a square box up to three, or one tick, and an own-words row. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WelcomeListsTest {
    private val mainDispatcher = MainDispatcherRule()
    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(mainDispatcher).around(compose)

    private val viewModel by lazy { WelcomeViewModel(FakeProfileRepository(), SavedStateHandle(), FakeNameVoice()) }

    private fun show(step: WelcomeStep) {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        viewModel.onContinue()
        if (step == WelcomeStep.Work) viewModel.skip()
        assertEquals(step, viewModel.state.value.step)
        compose.setContent {
            val state by viewModel.state.collectAsState()
            EnglishTutorTheme { StepContent(state, viewModel) }
        }
    }

    private fun row(text: String) = compose.onAllNodes(hasText(text, substring = true) and isToggleable()).onFirst()

    private fun tap(text: String) = row(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun pick(text: String) = compose.onAllNodes(hasText(text, substring = true) and isSelectable()).onFirst()

    private fun shows(text: String) = compose.onAllNodes(hasText(text)).onFirst().assertExists()

    @Test
    fun `why rows are at least 48 dp, count the ticks and stop at three`() {
        show(WelcomeStep.Why)

        row("Job interviews").assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("0 of 3").assertExists()
        tap("Job interviews")
        tap("Daily life")
        tap("Confidence")
        compose.onNodeWithText("3 of 3").assertExists()
        row("Job interviews").assertIsOn()
        row("Meetings and calls").assertIsNotEnabled()
        row("Job interviews").assertIsEnabled()

        tap("Daily life")
        compose.onNodeWithText("2 of 3").assertExists()
        row("Daily life").assertIsOff()
    }

    @Test
    fun `the other row opens a field for the learner's own words`() {
        show(WelcomeStep.Why)

        tap("Other")

        shows("Tell us in a few words")
    }

    @Test
    fun `work is one tick, and Something else opens a field`() {
        show(WelcomeStep.Work)

        shows("What work do you do?")
        pick("Software").performSemanticsAction(SemanticsActions.OnClick)
        pick("Software").assertIsSelected()
        pick("Something else…").performSemanticsAction(SemanticsActions.OnClick)
        pick("Something else…").assertIsSelected()
        pick("Software").assertIsNotSelected()
        shows("Your work or field")
    }
}
