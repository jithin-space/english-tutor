package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.TurnResult
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The short "Mm-hm" clip of an early reply (#173): heard once, but not part of "replay" or of the first-sound time. */
class ReplayClipTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()
    private val player = FakePlayer()
    private lateinit var viewModel: ConversationViewModel

    private val clip = ReplyAudio(byteArrayOf(1), "mp3", ack = true)
    private val sentence = ReplyAudio(byteArrayOf(2), "mp3", text = "Which office?")
    private val turn =
        TurnResult(
            transcript = "I went to office",
            reply = "Which office?",
            corrections = emptyList(),
            audio = null,
            turnId = 7,
        )

    @Before
    fun setUp() {
        viewModel =
            ConversationViewModel(
                repository,
                FakeRecorder(folder.root),
                player,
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
    fun `replay skips the clip and the first sound is the first sentence`() {
        repository.turnResults += Outcome.Success(turn.copy(chunks = flowOf(clip, sentence)))
        speak()
        val replyId =
            viewModel.state.value.messages
                .last()
                .id

        assertEquals(listOf(clip, sentence), player.played)
        assertEquals(1, repository.firstSounds.size)

        viewModel.replay(replyId)

        assertEquals(
            listOf<Byte>(2),
            player.played
                .last()
                .bytes
                .toList(),
        )
    }

    @Test
    fun `a reply that is only the clip reports no first sound`() {
        repository.turnResults += Outcome.Success(turn.copy(chunks = flowOf(clip)))

        speak()

        assertTrue(repository.firstSounds.isEmpty())
    }

    @Test
    fun `a reply without a clip is unchanged`() {
        repository.turnResults += Outcome.Success(turn.copy(chunks = flowOf(sentence)))
        speak()

        viewModel.replay(
            viewModel.state.value.messages
                .last()
                .id,
        )

        assertEquals(
            listOf<Byte>(2),
            player.played
                .last()
                .bytes
                .toList(),
        )
        assertEquals(2, player.played.size)
        assertEquals(1, repository.firstSounds.size)
    }
}
