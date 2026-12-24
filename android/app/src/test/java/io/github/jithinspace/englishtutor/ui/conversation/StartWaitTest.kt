package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The start of a session (#288): Cancel works at once, "Try again" shows after 20 seconds and repeats the call. */
@OptIn(ExperimentalCoroutinesApi::class)
class StartWaitTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()

    private fun viewModel() =
        ConversationViewModel(
            repository,
            FakeRecorder(folder.root),
            FakePlayer(),
            FakeSettingsRepository("https://tutor.example.org/", "test-token"),
            FakeSessionLength(),
            FakeSummarySource(repository),
        )

    private fun advance(millis: Long) {
        mainDispatcher.dispatcher.scheduler.advanceTimeBy(millis)
        mainDispatcher.dispatcher.scheduler.runCurrent()
    }

    @Test
    fun `cancel before the session exists goes back and starts nothing`() {
        repository.startGate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.startSession()
        assertEquals(Phase.Starting, viewModel.state.value.phase)

        assertTrue(viewModel.cancelStart())
        repository.startGate?.complete(Unit)
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))

        assertEquals(Phase.Idle, viewModel.state.value.phase)
        assertTrue(
            viewModel.state.value.messages
                .isEmpty(),
        )
        assertFalse(viewModel.cancelStart())
    }

    @Test
    fun `a start that takes 20 seconds offers Try again`() {
        repository.startGate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.startSession()

        advance(19_000)
        assertFalse(viewModel.state.value.startSlow)
        advance(1_500)

        assertTrue(viewModel.state.value.startSlow)
        assertEquals(Phase.Starting, viewModel.state.value.phase)
    }

    @Test
    fun `Try again repeats the same start call and the slow state clears`() {
        repository.startGate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.startSession("Travel", "c:bank")
        advance(21_000)

        repository.startGate = null
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.retryStart()

        assertEquals(listOf<String?>("Travel", "Travel"), repository.startTopics)
        assertEquals(listOf<String?>("c:bank", "c:bank"), repository.startSuggestionIds)
        assertEquals(Phase.Active, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.startSlow)
    }

    @Test
    fun `a quick start never shows the slow state`() {
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        val viewModel = viewModel()

        viewModel.startSession()
        advance(30_000)

        assertEquals(Phase.Active, viewModel.state.value.phase)
        assertFalse(viewModel.state.value.startSlow)
        assertNull(viewModel.state.value.error)
    }
}
