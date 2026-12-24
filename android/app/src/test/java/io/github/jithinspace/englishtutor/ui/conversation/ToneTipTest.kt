package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.SessionEndDto
import io.github.jithinspace.englishtutor.data.api.ToneTipDto
import io.github.jithinspace.englishtutor.data.toModel
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The wording tip (#265): what the server's `tone_tip` becomes, and the two answers. */
class ToneTipTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val repository = FakeTutorRepository()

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
    private val json = Json { ignoreUnknownKeys = true }

    private val tip =
        ToneTipDto(
            kind = "polite_request",
            title = "Softer requests at work",
            why = "Some requests were short.",
            insteadOf = "Send it.",
            example = "Could you send it, please?",
            note = "I can only read your words, not how they sound.",
        )

    @Test
    fun `a tip with its fields is read, and none is no card`() {
        assertEquals("Could you send it, please?", tip.toModel()?.example)
        assertNull(json.decodeFromString<SessionEndDto>("""{"session_id":"s","summary":"ok"}""").toneTip)
        val withTip =
            json.decodeFromString<SessionEndDto>(
                """{"session_id":"s","summary":"ok","tone_tip":{"kind":"k","title":"T","example":"E","extra":1}}""",
            )
        assertEquals("k", withTip.toneTip?.toModel()?.kind)
    }

    @Test
    fun `a tip with no kind, title or example is dropped`() {
        assertNull(tip.copy(kind = "").toModel())
        assertNull(tip.copy(title = " ").toModel())
        assertNull(tip.copy(example = "").toModel())
    }

    @Test
    fun `not for me hides the tip at once and tells the server`() {
        viewModel.dismissTip("polite_request")

        assertEquals(TipAnswer.Dismissed, viewModel.state.value.tipAnswer)
        assertEquals(listOf("polite_request"), repository.tipsDismissed)
    }

    @Test
    fun `practise this says it is in the plan once the server took it`() {
        viewModel.practiseTip("polite_request")

        assertEquals(TipAnswer.Practising, viewModel.state.value.tipAnswer)
        assertFalse(viewModel.state.value.tipProblem)
        assertEquals(listOf("polite_request"), repository.tipsPractised)
    }

    @Test
    fun `a failed practise keeps the card and says so`() {
        repository.tipResult = Outcome.Failure(TutorError.Network)

        viewModel.practiseTip("polite_request")

        assertNull(viewModel.state.value.tipAnswer)
        assertTrue(viewModel.state.value.tipProblem)
        assertNotNull(repository.tipsPractised.firstOrNull())
    }
}
