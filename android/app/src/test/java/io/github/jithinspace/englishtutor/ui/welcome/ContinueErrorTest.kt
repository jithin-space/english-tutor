package io.github.jithinspace.englishtutor.ui.welcome

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The red "choose one" state shows only after Continue was pressed with the required answer missing. */
class ContinueErrorTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val viewModel by lazy { WelcomeViewModel(FakeProfileRepository(), SavedStateHandle(), FakeNameVoice()) }
    private val state get() = viewModel.state.value

    private fun toWhy() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        viewModel.onContinue()
        assertEquals(WelcomeStep.Why, state.step)
    }

    @Test
    fun `a step with nothing chosen shows no error until Continue is pressed`() {
        toWhy()

        assertFalse(state.showError)
        assertTrue(state.canPress)
    }

    @Test
    fun `Continue with nothing chosen stays on the step and shows the error`() {
        toWhy()

        viewModel.onContinue()

        assertEquals(WelcomeStep.Why, state.step)
        assertTrue(state.showError)
    }

    @Test
    fun `choosing an answer clears the error`() {
        toWhy()
        viewModel.onContinue()

        viewModel.toggleGoal(Goal.entries.first { it != Goal.Other })

        assertFalse(state.showError)
        assertTrue(state.canContinue)
    }

    @Test
    fun `the error does not follow the learner to another step`() {
        toWhy()
        viewModel.onContinue()

        viewModel.skip()

        assertEquals(WelcomeStep.Work, state.step)
        assertFalse(state.showError)
    }

    @Test
    fun `the name step keeps its Continue off and never shows the choose error`() {
        viewModel.onContinue()

        assertFalse(state.canPress)
        assertFalse(state.showError)
        assertEquals(WelcomeStep.Name, state.step)
    }

    @Test
    fun `a Something else name with a digit on the tutor step explains itself after Continue`() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        assertEquals(WelcomeStep.Tutor, state.step)
        viewModel.toggleTutorElse()
        viewModel.onTutorChange("R2D2")

        viewModel.onContinue()

        assertEquals(WelcomeStep.Tutor, state.step)
        assertTrue(state.showError)
    }
}
