package io.github.jithinspace.englishtutor.ui.profile

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.profile.Level
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.Strictness
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeProfileRepository()

    private val kept =
        Profile(
            displayName = "Jithin",
            level = Level.Intermediate,
            strictness = Strictness.Gentle,
            goals = "Speak clearly in meetings",
            interests = listOf("cooking", "maps"),
            dailyTargetMinutes = 15,
        )

    @Test
    fun `loading fills the form`() {
        repository.loadResult = Outcome.Success(kept)

        val state = ProfileViewModel(repository, FakeNameVoice()).state.value

        assertTrue(state.loaded)
        assertEquals("Jithin", state.displayName)
        assertEquals(Level.Intermediate, state.level)
        assertEquals("cooking, maps", state.interestsText)
        assertEquals(15, state.dailyTargetMinutes)
    }

    @Test
    fun `saving sends the whole profile, not only the edited field`() {
        repository.loadResult = Outcome.Success(kept)
        val viewModel = ProfileViewModel(repository, FakeNameVoice())

        viewModel.edit { it.copy(tutorName = "Asha") }
        viewModel.save()

        assertEquals(listOf(kept.copy(tutorName = "Asha")), repository.saved)
        assertTrue(viewModel.state.value.saved)
        assertFalse(viewModel.state.value.saving)
    }

    @Test
    fun `saving is blocked until the profile was read`() {
        repository.loadResult = Outcome.Failure(TutorError.Network)
        val viewModel = ProfileViewModel(repository, FakeNameVoice())

        viewModel.edit { it.copy(displayName = "Someone") }
        viewModel.save()

        assertTrue(repository.saved.isEmpty())
        assertEquals(ProfileProblem.Offline, viewModel.state.value.loadProblem)
    }

    @Test
    fun `a failed load can be retried`() {
        repository.loadResult = Outcome.Failure(TutorError.Unauthorized)
        val viewModel = ProfileViewModel(repository, FakeNameVoice())
        assertEquals(ProfileProblem.Token, viewModel.state.value.loadProblem)

        repository.loadResult = Outcome.Success(kept)
        viewModel.load()

        assertNull(viewModel.state.value.loadProblem)
        assertTrue(viewModel.state.value.loaded)
        assertEquals(2, repository.loads)
    }

    @Test
    fun `a refused save shows a problem and keeps the typed values`() {
        repository.loadResult = Outcome.Success(kept)
        repository.saveError = TutorError.Server(422, null)
        val viewModel = ProfileViewModel(repository, FakeNameVoice())

        viewModel.edit { it.copy(goals = "New goal") }
        viewModel.save()

        assertEquals(ProfileProblem.Other, viewModel.state.value.saveProblem)
        assertEquals("New goal", viewModel.state.value.goals)
        assertFalse(viewModel.state.value.saved)
    }

    @Test
    fun `interests are trimmed, deduplicated and limited`() {
        assertEquals(listOf("a", "b"), parseInterests(" a , b,A,, \n"))
        assertEquals(10, parseInterests((1..15).joinToString(",")).size)
        assertEquals(30, parseInterests("x".repeat(40)).single().length)
        assertTrue(parseInterests("  ").isEmpty())
    }
}
