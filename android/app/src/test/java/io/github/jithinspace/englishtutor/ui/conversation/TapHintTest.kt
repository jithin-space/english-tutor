package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.testing.FakePlayer
import io.github.jithinspace.englishtutor.testing.FakeRecorder
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTapHint
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** "or tap once to start": shown in the first three sessions, and not after the learner has tapped. */
class TapHintTest {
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
                FakeTapHint(),
            )
    }

    private fun startSession() {
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi there!", null))
        viewModel.startSession()
    }

    @Test
    fun `shows in the first three sessions only`() {
        val shown = mutableListOf<Boolean>()
        repeat(4) {
            startSession()
            shown += viewModel.state.value.showTapHint
            repository.endResults += Outcome.Success(SessionSummary("Good.", emptyList(), emptyList(), emptyList()))
            viewModel.endSession()
        }

        assertEquals(listOf(true, true, true, false), shown)
    }

    @Test
    fun `goes once the learner has tapped`() {
        startSession()
        assertTrue(viewModel.state.value.showTapHint)

        viewModel.onTalkPressed()
        viewModel.onTapModeStarted()

        assertFalse(viewModel.state.value.showTapHint)
    }
}
