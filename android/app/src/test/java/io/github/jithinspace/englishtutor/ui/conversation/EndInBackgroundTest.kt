package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A talk that closes at once while its summary is prepared (#291): pending, ready, failed and "Try again". */
class EndInBackgroundTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private val source = FakeSummarySource(repository)
    private val summary = SessionSummary("Good session.", listOf("Fluent"), emptyList(), listOf("Articles"))

    private fun startedViewModel(): ConversationViewModel {
        val viewModel =
            ConversationViewModel(
                repository,
                FakeRecorder(folder.root),
                FakePlayer(),
                FakeSettingsRepository("https://tutor.example.org/", "test-token"),
                FakeSessionLength(),
                source,
            )
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.startSession()
        return viewModel
    }

    private fun advance(millis: Long) {
        mainDispatcher.dispatcher.scheduler.advanceTimeBy(millis)
        mainDispatcher.dispatcher.scheduler.runCurrent()
    }

    @Test
    fun `the page waits while the summary is pending and shows it when ready`() {
        val viewModel = startedViewModel()
        repository.endResults += Outcome.Success(summary)
        source.statuses += Outcome.Success(SummaryStatus.Pending)

        viewModel.endSession()

        assertEquals(Phase.Ending, viewModel.state.value.phase)
        advance(2_000)
        assertEquals(Phase.Ended, viewModel.state.value.phase)
        assertEquals(summary, viewModel.state.value.summary)
    }

    @Test
    fun `Try again after a few missed answers asks for the summary again when the server says it is not failed`() {
        val viewModel = startedViewModel()
        repository.endResults += Outcome.Success(summary)
        repeat(5) { source.statuses += Outcome.Failure(TutorError.Network) }

        viewModel.endSession()
        advance(10_000)

        assertTrue(viewModel.state.value.summaryFailed)
        source.retryAnswer = Outcome.Failure(TutorError.SessionGone)
        viewModel.retrySummary()

        assertEquals(Phase.Ended, viewModel.state.value.phase)
        assertEquals(summary, viewModel.state.value.summary)
    }

    @Test
    fun `an end whose answer was lost and then refused as already ended goes on to wait for the summary`() {
        val viewModel = startedViewModel()
        source.ready = summary
        source.endAnswer = Outcome.Failure(TutorError.SessionGone)

        viewModel.endSession()

        assertEquals(Phase.Ended, viewModel.state.value.phase)
        assertEquals(summary, viewModel.state.value.summary)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a failed preparation offers Try again, which asks once more and then shows the summary`() {
        val viewModel = startedViewModel()
        repository.endResults += Outcome.Success(summary)
        source.statuses += Outcome.Success(SummaryStatus.Failed)

        viewModel.endSession()

        assertEquals(Phase.Ending, viewModel.state.value.phase)
        assertTrue(viewModel.state.value.summaryFailed)

        viewModel.retrySummary()

        assertEquals(1, source.retried)
        assertFalse(viewModel.state.value.summaryFailed)
        assertEquals(Phase.Ended, viewModel.state.value.phase)
    }
}
