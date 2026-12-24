package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** "Continue" on a past conversation (#304) sends that conversation's id, also on a retry. */
class ContinueStartTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()

    private fun model() =
        ConversationViewModel(
            repository,
            FakeRecorder(folder.root),
            FakePlayer(),
            FakeSettingsRepository("https://tutor.example.org/", "test-token"),
            FakeSessionLength(),
            FakeSummarySource(repository),
        )

    @Test
    fun `sends the earlier conversation's id and starts a session`() {
        repository.startResults += Outcome.Success(SessionStart("s2", "Welcome back.", null, topic = "Ordering coffee"))
        val viewModel = model()

        viewModel.startSession(continueSessionId = "old1")

        assertEquals(listOf<String?>("old1"), repository.startContinueIds)
        assertEquals("Ordering coffee", viewModel.state.value.topic)
    }

    @Test
    fun `a retry after a failed start sends the same id and a plain start sends none`() {
        repository.startResults += Outcome.Failure(TutorError.Network)
        repository.startResults += Outcome.Success(SessionStart("s2", "Hi!", null))
        val viewModel = model()

        viewModel.startSession(continueSessionId = "old1")
        viewModel.retry()

        assertEquals(listOf<String?>("old1", "old1"), repository.startContinueIds)
    }
}
