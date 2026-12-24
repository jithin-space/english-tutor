package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Extension
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.TurnResult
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** "Time is up" and "5 more minutes" (#188), and the stop at three times the length. */
class TimeUpTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private val summary = SessionSummary("Good session.", listOf("Fluent"), emptyList(), listOf("Articles"))
    private val turn = TurnResult("Hello", "Which office?", emptyList(), ReplyAudio(byteArrayOf(2), "mp3"), turnId = 7)

    // Built on first use: the TemporaryFolder rule runs after the properties are set.
    private val viewModel by lazy {
        ConversationViewModel(
            repository,
            FakeRecorder(folder.root),
            FakePlayer(),
            FakeSettingsRepository("https://tutor.example.org/", "test-token"),
            FakeSessionLength(),
            FakeSummarySource(repository),
        )
    }

    private fun startTimed() {
        repository.startResults +=
            Outcome.Success(SessionStart("s1", "Hi!", ReplyAudio(byteArrayOf(1), "mp3"), minutes = 5))
        viewModel.startSession()
    }

    private fun speak() {
        viewModel.onTalkPressed()
        viewModel.onTalkReleased()
    }

    @Test
    fun `time is up only when the goodbye came with no time left, counting the extra minutes`() {
        val state = ConversationUiState(minutes = 5, timerStartMillis = 1_000L)

        assertTrue(timeIsUp(state, goodbye = true, nowMillis = 1_000L + 5 * 60_000L))
        assertFalse(timeIsUp(state, goodbye = true, nowMillis = 1_000L + 4 * 60_000L))
        assertFalse(timeIsUp(state, goodbye = false, nowMillis = 1_000L + 6 * 60_000L))
        assertFalse(timeIsUp(state.copy(extraMinutes = 5), goodbye = true, nowMillis = 1_000L + 6 * 60_000L))
        assertFalse(timeIsUp(state.copy(minutes = null), goodbye = true, nowMillis = 1_000L + 60 * 60_000L))
    }

    @Test
    fun `five more minutes adds them to the clock and drops the goodbye`() {
        startTimed()
        repository.turnResults += Outcome.Success(turn.copy(endSession = true))
        speak()

        viewModel.extendSession()

        val state = viewModel.state.value
        assertEquals(listOf("s1"), repository.extended)
        assertEquals(5, state.extraMinutes)
        assertEquals(10, state.totalMinutes)
        assertFalse(state.endsAfterReply)
        assertEquals(Phase.Active, state.phase)
    }

    @Test
    fun `a refused extension finishes with the summary`() {
        startTimed()
        repository.extendResult = Outcome.Failure(TutorError.ExtendRefused)
        repository.endResults += Outcome.Success(summary)

        viewModel.extendSession()

        assertEquals(Phase.Ended, viewModel.state.value.phase)
        assertNotNull(viewModel.state.value.summary)
    }

    @Test
    fun `a network failure keeps the card and retry asks again`() {
        startTimed()
        repository.extendResult = Outcome.Failure(TutorError.Network)

        viewModel.extendSession()

        assertEquals(RetryAction.ExtendSession, viewModel.state.value.retryAction)
        repository.extendResult = Outcome.Success(Extension(5.0, 5))
        viewModel.retry()
        assertEquals(5, viewModel.state.value.extraMinutes)
        assertEquals(2, repository.extended.size)
    }

    @Test
    fun `a talk stopped at three times the length goes to the summary with a kind line, no error`() {
        startTimed()
        repository.turnResults += Outcome.Failure(TutorError.SessionTooLong)
        repository.endResults += Outcome.Success(summary)

        speak()

        val state = viewModel.state.value
        assertEquals(Phase.Ended, state.phase)
        assertEquals(Notice.TooLong, state.notice)
        assertEquals(null, state.error)
        assertNotNull(state.summary)
    }
}
