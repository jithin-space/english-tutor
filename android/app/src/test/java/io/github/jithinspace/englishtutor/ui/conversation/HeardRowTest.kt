package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The learner's words show as soon as the server sends them, before Lily's sound (#298). */
class HeardRowTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private lateinit var viewModel: ConversationViewModel

    private val sentence = ReplyAudio(byteArrayOf(2), "mp3", text = "Which office?")
    private val later = CompletableDeferred<Outcome<TurnResult>>()
    private val early =
        TurnResult(
            transcript = "",
            reply = "",
            corrections = emptyList(),
            audio = null,
            chunks = flowOf(sentence),
            textLater = later,
            heard = "I went to office",
        )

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
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.startSession()
    }

    private fun speak() {
        viewModel.onTalkPressed()
        viewModel.onTalkReleased()
    }

    @Test
    fun `the learner's sentence shows at once and becomes the final row when the turn arrives`() {
        repository.turnResults += Outcome.Success(early)

        speak()

        assertEquals(
            "I went to office",
            viewModel.state.value.yourWords
                ?.transcript,
        )
        val rows = viewModel.state.value.messages.size

        later.complete(
            Outcome.Success(TurnResult("I went to the office", "Which office?", emptyList(), null, turnId = 3)),
        )

        assertEquals(
            "I went to the office",
            viewModel.state.value.yourWords
                ?.transcript,
        )
        assertEquals(rows + 1, viewModel.state.value.messages.size)
        assertEquals(
            "Which office?",
            viewModel.state.value.question
                ?.text,
        )
    }

    @Test
    fun `a failure after heard takes the provisional sentence back`() {
        repository.turnResults += Outcome.Success(early)
        speak()

        later.complete(Outcome.Failure(TutorError.TutorTimeout))

        assertTrue(viewModel.state.value.yourWords == null)
        assertEquals(TutorError.TutorTimeout, viewModel.state.value.error)
    }
}
