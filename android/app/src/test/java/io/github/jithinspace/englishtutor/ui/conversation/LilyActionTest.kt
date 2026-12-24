package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.LilyAction
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionStart
import io.github.jithinspace.englishtutor.data.TurnResult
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

/** Lily's `action` on a reply: the app obeys only the known list, and never opens a screen by itself. */
class LilyActionTest {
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
        repository.startResults += Outcome.Success(SessionStart("s1", "Hi!", null, topic = "Travel"))
        viewModel.startSession()
    }

    private fun reply(
        action: LilyAction,
        topic: String? = null,
    ) {
        repository.turnResults +=
            Outcome.Success(TurnResult("Yes", "Great.", emptyList(), null, action = action, topic = topic))
        viewModel.onTalkPressed()
        viewModel.onTalkReleased()
    }

    @Test
    fun `a spoken yes that was accepted moves the topic line and nothing else`() {
        reply(LilyAction.ResumeActivity, topic = "Client call")

        assertEquals("Client call", viewModel.state.value.topic)
        assertNull(viewModel.state.value.actionChip)
        assertEquals(Phase.Active, viewModel.state.value.phase)
    }

    @Test
    fun `a start with no topic keeps the topic as it was`() {
        reply(LilyAction.StartActivity)

        assertEquals("Travel", viewModel.state.value.topic)
    }

    @Test
    fun `show progress and show plan become chips the learner may tap`() {
        reply(LilyAction.ShowProgress)
        assertEquals(ActionChip.Progress, viewModel.state.value.actionChip)

        reply(LilyAction.ShowPlan)
        assertEquals(ActionChip.Plan, viewModel.state.value.actionChip)
    }

    @Test
    fun `the next reply without an action takes the chip away, and so does a tap`() {
        reply(LilyAction.ShowPlan)
        reply(LilyAction.None)
        assertNull(viewModel.state.value.actionChip)

        reply(LilyAction.ShowProgress)
        viewModel.clearActionChip()
        assertNull(viewModel.state.value.actionChip)
    }

    @Test
    fun `change plan and unknown actions do nothing here`() {
        reply(LilyAction.ChangePlan)
        assertNull(viewModel.state.value.actionChip)
        assertEquals("Travel", viewModel.state.value.topic)

        reply(LilyAction.parse("launch_rocket"))
        assertNull(viewModel.state.value.actionChip)
    }
}
