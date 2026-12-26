package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Leaving a talk in which nothing was said: no summary is asked for, and the screen is reset. */
class LeaveEmptyTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()

    private fun startedViewModel(): ConversationViewModel {
        val viewModel =
            ConversationViewModel(
                repository,
                FakeRecorder(folder.root),
                FakePlayer(),
                FakeSettingsRepository("https://tutor.example.org/", "test-token"),
                FakeSessionLength(),
                FakeSummarySource(repository),
            )
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.startSession()
        return viewModel
    }

    @Test
    fun `leaving an empty talk does not end the session and resets the state`() {
        val viewModel = startedViewModel()
        repository.endResults += Outcome.Success(SessionSummary("Good.", emptyList(), emptyList(), emptyList()))

        viewModel.leaveEmpty()

        assertEquals("no end call was made", 1, repository.endResults.size)
        assertEquals(Phase.Idle, viewModel.state.value.phase)
        assertNull(viewModel.state.value.summary)
        assertEquals(0, viewModel.state.value.learnerTurns)
    }

    @Test
    fun `a turn that is still being sent counts as a turn`() {
        val sending = ConversationUiState(sendingSinceMillis = 1L)

        assertEquals(1, sending.learnerTurns)
        assertEquals(0, ConversationUiState().learnerTurns)
    }
}
