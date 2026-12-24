package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.summary.LateSummary
import io.github.jithinspace.englishtutor.data.summary.WaitingSummary
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The summary the learner did not wait for (#291, #293): remembered, then asked for until it is ready or failed. */
class LateSummaryViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val store = FakeLateSummary()
    private val source = FakeSummarySource(FakeTutorRepository())
    private val summary = SessionSummary("Good session.", listOf("Fluent"), emptyList(), listOf("Articles"))
    private val viewModel by lazy { LateSummaryViewModel(store, source) }

    private fun advance(millis: Long) {
        mainDispatcher.dispatcher.scheduler.advanceTimeBy(millis)
        mainDispatcher.dispatcher.scheduler.runCurrent()
    }

    @Test
    fun `leaving the preparing page remembers the talk`() {
        viewModel.keepWaiting("s1", 7)

        assertEquals(WaitingSummary("s1", 7), store.value.value)
    }

    @Test
    fun `nothing waiting shows nothing`() {
        viewModel.check()

        assertEquals(LateState.None, viewModel.state.value)
    }

    @Test
    fun `a summary still being made shows pending and then ready when it arrives`() {
        store.value.value = WaitingSummary("s1", 7)
        source.statuses += Outcome.Success(SummaryStatus.Pending)
        source.statuses += Outcome.Success(SummaryStatus.Ready(summary))

        viewModel.check()
        assertEquals(LateState.Pending, viewModel.state.value)

        advance(5_000)
        assertEquals(LateState.Ready(summary, 7), viewModel.state.value)
    }

    @Test
    fun `a failed summary says so and Try again asks the server once more`() {
        store.value.value = WaitingSummary("s1", 7)
        source.statuses += Outcome.Success(SummaryStatus.Failed)
        viewModel.check()
        assertEquals(LateState.Failed, viewModel.state.value)

        source.statuses += Outcome.Success(SummaryStatus.Ready(summary))
        viewModel.retry()

        assertEquals(1, source.retried)
        assertEquals(LateState.Ready(summary, 7), viewModel.state.value)
    }

    @Test
    fun `an answer that does not come shows nothing new and never claims failure`() {
        store.value.value = WaitingSummary("s1", 7)
        repeat(3) { source.statuses += Outcome.Failure(TutorError.Network) }

        viewModel.check()
        advance(20_000)

        assertEquals(LateState.None, viewModel.state.value)
    }

    @Test
    fun `done forgets the talk`() {
        store.value.value = WaitingSummary("s1", 7)
        source.statuses += Outcome.Success(SummaryStatus.Ready(summary))
        viewModel.check()

        viewModel.done()

        assertEquals(LateState.None, viewModel.state.value)
        assertNull(store.value.value)
    }
}

private class FakeLateSummary : LateSummary {
    val value = MutableStateFlow<WaitingSummary?>(null)
    override val waiting: Flow<WaitingSummary?> = value

    override suspend fun keepWaiting(summary: WaitingSummary) {
        value.value = summary
    }

    override suspend fun clear() {
        value.value = null
    }
}
