package io.github.jithinspace.englishtutor.ui.welcome

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.profile.AgeGroup
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.Strictness
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WelcomeViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeProfileRepository()
    private val handle = SavedStateHandle()

    // Built on first use, inside the test: its scope must see the test dispatcher the rule sets.
    private val viewModel by lazy { WelcomeViewModel(repository, handle, FakeNameVoice()) }

    private val step get() = viewModel.state.value.step

    private fun toGuide(name: String = "Asha") {
        viewModel.onNameChange(name)
        viewModel.onContinue()
        repeat(5) { viewModel.skip() }
    }

    @Test
    fun `only a name lets the flow start`() {
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onContinue()
        assertEquals(WelcomeStep.Name, step)

        viewModel.onNameChange("  ")
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onNameChange("Asha")
        viewModel.onContinue()

        assertEquals(WelcomeStep.Tutor, step)
    }

    @Test
    fun `starts with the name the profile already has`() {
        repository.loadResult = Outcome.Success(Profile(displayName = "Jithin"))

        val model = WelcomeViewModel(repository, SavedStateHandle(), FakeNameVoice())

        assertEquals("Jithin", model.state.value.name)
        assertTrue(model.state.value.canContinue)
    }

    @Test
    fun `keeps a name already typed instead of the profile's`() {
        repository.loadResult = Outcome.Success(Profile(displayName = "Jithin"))

        val model = WelcomeViewModel(repository, SavedStateHandle(mapOf("name" to "Asha")), FakeNameVoice())

        assertEquals("Asha", model.state.value.name)
    }

    @Test
    fun `the name cannot be skipped`() {
        viewModel.skip()

        assertEquals(WelcomeStep.Name, step)
    }

    @Test
    fun `at most three reasons can be picked and a tap again removes one`() {
        viewModel.toggleGoal(Goal.Interviews)
        viewModel.toggleGoal(Goal.Meetings)
        viewModel.toggleGoal(Goal.Clients)
        viewModel.toggleGoal(Goal.Daily)

        assertEquals(listOf(Goal.Interviews, Goal.Meetings, Goal.Clients), viewModel.state.value.goals)

        viewModel.toggleGoal(Goal.Meetings)
        viewModel.toggleGoal(Goal.Daily)

        assertEquals(listOf(Goal.Interviews, Goal.Clients, Goal.Daily), viewModel.state.value.goals)
    }

    @Test
    fun `a tap on a level or an age only selects, Continue moves on`() =
        runTest {
            toGuide()
            viewModel.back()
            viewModel.back()
            assertEquals(WelcomeStep.Level, step)

            viewModel.pickLevel(Level.Intermediate)
            advanceTimeBy(5_000)
            assertEquals(WelcomeStep.Level, step)
            assertTrue(viewModel.state.value.canContinue)

            viewModel.onContinue()
            viewModel.pickAge(AgeGroup.From25To34)
            advanceTimeBy(5_000)
            assertEquals(WelcomeStep.Age, step)
            assertTrue(viewModel.state.value.canContinue)
        }

    @Test
    fun `back on the first step leaves the flow and keeps the answers`() {
        viewModel.onNameChange("Asha")

        assertFalse(viewModel.back())
        assertEquals("Asha", viewModel.state.value.name)
    }

    @Test
    fun `skip drops that step's answer and moves on`() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        viewModel.onContinue()
        viewModel.toggleGoal(Goal.Daily)

        viewModel.skip()

        assertTrue(
            viewModel.state.value.goals
                .isEmpty(),
        )
        assertEquals(WelcomeStep.Work, step)
        assertTrue(WelcomeStep.Why in viewModel.state.value.skipped)
    }

    @Test
    fun `answers are kept when the app is closed and reopened`() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        viewModel.onContinue()
        viewModel.toggleGoal(Goal.Meetings)
        viewModel.onContinue()
        viewModel.onWorkChange("Software")

        val reopened = WelcomeViewModel(repository, handle, FakeNameVoice()).state.value

        assertEquals(WelcomeStep.Work, reopened.step)
        assertEquals("Asha", reopened.name)
        assertEquals(listOf(Goal.Meetings), reopened.goals)
        assertEquals("Software", reopened.work)
    }

    @Test
    fun `other needs its own words, which are saved instead of the word Other`() {
        viewModel.onNameChange("Asha")
        viewModel.onContinue()
        viewModel.onContinue()
        viewModel.toggleGoal(Goal.Meetings)
        viewModel.toggleGoal(Goal.Other)
        assertFalse(viewModel.state.value.canContinue)

        viewModel.onOtherGoalChange(" Wedding speech ")
        assertTrue(viewModel.state.value.canContinue)
        assertEquals(listOf("Meetings and calls", "Wedding speech"), topics(viewModel.state.value))
    }

    @Test
    fun `finishing saves the answers on top of the profile and tells the server which steps were answered`() {
        repository.loadResult =
            Outcome.Success(Profile(displayName = "Old", strictness = Strictness.Strict, interests = listOf("maps")))
        viewModel.onNameChange(" Asha ")
        viewModel.onContinue()
        viewModel.onContinue()
        viewModel.toggleGoal(Goal.Meetings)
        viewModel.onContinue()
        viewModel.onWorkChange("Software")
        viewModel.onContinue()
        viewModel.pickLevel(Level.Intermediate)
        viewModel.onContinue()
        viewModel.skip()
        viewModel.onContinue()

        val saved = repository.saved.single()
        assertEquals("Asha", saved.displayName)
        assertEquals("Meetings and calls", saved.goals)
        assertEquals("Software", saved.jobDomain)
        assertEquals(Level.Intermediate, saved.level)
        assertNull(saved.ageGroup)
        assertEquals(Strictness.Strict, saved.strictness)
        assertEquals(listOf("maps"), saved.interests)
        val (answered, skipped) = repository.welcomes.single()
        assertEquals(listOf("name", "goals", "work", "level", "talk_guide"), answered)
        assertEquals(listOf("age_group"), skipped)
        assertTrue(viewModel.state.value.done)
        assertEquals("Meetings and calls (Software)", viewModel.state.value.firstTopic)
    }

    @Test
    fun `a skipped age keeps the one already on the profile`() {
        repository.loadResult = Outcome.Success(Profile(ageGroup = AgeGroup.Over45))
        toGuide()

        viewModel.onContinue()

        assertEquals(AgeGroup.Over45, repository.saved.single().ageGroup)
    }

    @Test
    fun `without a reason the first session has no topic`() {
        toGuide()

        viewModel.onContinue()

        assertTrue(viewModel.state.value.done)
        assertNull(viewModel.state.value.firstTopic)
        assertEquals(listOf("goals", "work", "level", "age_group"), repository.welcomes.single().second)
    }

    @Test
    fun `a failed save keeps the answers and the same button tries again`() {
        repository.saveError = TutorError.Network
        toGuide()

        viewModel.onContinue()

        assertTrue(viewModel.state.value.failed)
        assertFalse(viewModel.state.value.done)
        assertEquals("Asha", viewModel.state.value.name)
        assertTrue(repository.welcomes.isEmpty())

        repository.saveError = null
        viewModel.retry()

        assertTrue(viewModel.state.value.done)
        assertEquals(1, repository.welcomes.size)
    }

    @Test
    fun `a failed welcome call is a failure too, so the learner is shown the page again next time`() {
        repository.welcomeError = TutorError.Timeout
        toGuide()

        viewModel.onContinue()

        assertTrue(viewModel.state.value.failed)
        assertFalse(viewModel.state.value.done)
    }
}
