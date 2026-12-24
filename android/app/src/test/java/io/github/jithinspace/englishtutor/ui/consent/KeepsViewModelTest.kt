package io.github.jithinspace.englishtutor.ui.consent

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeConsentRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import io.github.jithinspace.englishtutor.testing.sampleKeeps
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class KeepsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeConsentRepository()

    // Built on first use: its init starts a coroutine, which needs the test dispatcher the rule sets.
    private val viewModel by lazy { KeepsViewModel(repository) }

    @Test
    fun `the page shows the server's words`() {
        assertEquals(KeepsState.Loaded(sampleKeeps()), viewModel.state.value)
    }

    @Test
    fun `an older server or a failure shows the plain message, and Try again loads the words`() {
        repository.keepsResult = Outcome.Failure(TutorError.Server(404, null))
        assertEquals(KeepsState.Failed, viewModel.state.value)

        repository.keepsResult = Outcome.Success(sampleKeeps())
        viewModel.load()

        assertEquals(KeepsState.Loaded(sampleKeeps()), viewModel.state.value)
    }
}
