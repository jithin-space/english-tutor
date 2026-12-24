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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** A session started from Lily's suggestion sends its id, also on a retry, and shows the topic the server used. */
class SuggestionStartTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private lateinit var viewModel: ConversationViewModel

    @Before
    fun setUp() {
        viewModel =
            ConversationViewModel(
                repository,
                FakeRecorder(folder.root),
                FakePlayer(),
                FakeSettingsRepository("https://tutor.example.org/", "test-token"),
                FakeSessionLength(),
                FakeSummarySource(repository),
            )
    }

    @Test
    fun `sends the suggestion id and shows the topic the server picked`() {
        repository.startResults +=
            Outcome.Success(SessionStart("s1", "Welcome back.", null, topic = "Client call", suggestionAccepted = true))

        viewModel.startSession(suggestionId = "a12")

        assertEquals(listOf<String?>("a12"), repository.startSuggestionIds)
        assertEquals("Client call", viewModel.state.value.topic)
    }

    @Test
    fun `a suggestion the server did not take still starts a normal session`() {
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi!", null, suggestionAccepted = false))

        viewModel.startSession(suggestionId = "old")

        assertEquals(Phase.Active, viewModel.state.value.phase)
        assertNull(viewModel.state.value.topic)
    }

    @Test
    fun `a retry after a failed start sends the same suggestion id`() {
        repository.startResults += Outcome.Failure(TutorError.Network)
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi!", null, suggestionAccepted = true))

        viewModel.startSession(suggestionId = "a12")
        viewModel.retry()

        assertEquals(listOf<String?>("a12", "a12"), repository.startSuggestionIds)
    }
}
