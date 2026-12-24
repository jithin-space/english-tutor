package io.github.jithinspace.englishtutor.ui.welcome

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import io.github.jithinspace.englishtutor.ui.components.ONBOARDING_STEPS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The tutor-name step (3 of 7): a name for the tutor, kept on the profile; the server never hears the step. */
class TutorStepTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeProfileRepository()
    private val handle = SavedStateHandle()
    private val viewModel by lazy { WelcomeViewModel(repository, handle, FakeNameVoice()) }
    private val state get() = viewModel.state.value

    private fun toTutor() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        assertEquals(WelcomeStep.Tutor, state.step)
    }

    @Test
    fun `the tutor step comes right after the name, so the flow has seven steps`() {
        assertEquals(listOf(WelcomeStep.Name, WelcomeStep.Tutor, WelcomeStep.Why), WelcomeStep.entries.take(3))
        assertEquals(7, ONBOARDING_STEPS)
    }

    @Test
    fun `the tutor step is number 3 of 7 for the eyebrow`() {
        assertEquals(3, WelcomeStep.Tutor.ordinal + 2)
        assertEquals(7, ONBOARDING_STEPS)
    }

    @Test
    fun `Continue is on at once and keeps the name the tutor already has`() {
        toTutor()

        assertTrue(state.canContinue)
        assertEquals("", state.tutor)
    }

    @Test
    fun `a name tile sets the tutor name and a later tile replaces it`() {
        toTutor()

        viewModel.pickTutor("Maya")
        viewModel.pickTutor("Asha")

        assertEquals("Asha", state.tutor)
        assertFalse(state.tutorElse)
    }

    @Test
    fun `Something else takes a name of letters, at most 20`() {
        toTutor()
        viewModel.toggleTutorElse()

        viewModel.onTutorChange("R2D2")
        assertFalse(state.canContinue)

        viewModel.onTutorChange("Meera")
        assertTrue(state.canContinue)

        viewModel.onTutorChange("x".repeat(30))
        assertFalse(state.canContinue)
        assertEquals(NameProblem.TooLong, tutorNameProblem(state.tutor))
    }

    @Test
    fun `skipping the step keeps the tutor as it was`() {
        toTutor()
        viewModel.pickTutor("Maya")

        viewModel.skip()

        assertEquals("", state.tutor)
        assertEquals(WelcomeStep.Why, state.step)
    }

    @Test
    fun `the chosen name is saved on the profile, and the server is not told about this step`() {
        repository.loadResult = Outcome.Success(Profile(displayName = "Old", tutorName = "Lily"))
        toTutor()
        viewModel.pickTutor("Maya")
        viewModel.onContinue()
        repeat(4) { viewModel.skip() }
        viewModel.onContinue()

        assertEquals("Maya", repository.saved.single().tutorName)
        val (answered, skipped) = repository.welcomes.single()
        assertEquals(listOf("name", "talk_guide"), answered)
        assertFalse("tutor_name" in answered + skipped)
    }

    @Test
    fun `an untouched step leaves the profile's tutor name alone`() {
        repository.loadResult = Outcome.Success(Profile(displayName = "Old", tutorName = "Leela"))
        toTutor()
        repeat(5) { viewModel.skip() }
        viewModel.onContinue()

        assertEquals("Leela", repository.saved.single().tutorName)
    }
}
