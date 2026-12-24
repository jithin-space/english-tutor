package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.ConversationPage
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.Situation
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** The Continue card on Home (#304): offered for a cut-off talk only, and never over something the learner chose. */
class HomeContinueTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()

    private fun talk(
        id: String,
        stopped: Boolean,
    ) = Conversation(id, "Ordering coffee", Instant.parse("2026-12-23T18:40:00Z"), 4f, 38, stopped, "What size?", null)

    private fun viewModel(vararg talks: Conversation): HomeViewModel {
        repository.conversationsResult = Outcome.Success(ConversationPage(talks.toList(), null))
        return HomeViewModel(
            repository,
            FakeFocusRepository(),
            FakeSettingsRepository("https://tutor.example.org/", "token"),
            ConnectionNotice(),
            FakeFeedbackRepository(),
            FakeProfileRepository(),
            FakeSessionLength(),
        ).also { it.refresh() }
    }

    @Test
    fun `a talk that was cut off is offered to continue`() {
        val model = viewModel(talk("a", stopped = true), talk("b", stopped = false))

        assertEquals(
            "a",
            model.state.value.continueCard
                ?.id,
        )
    }

    @Test
    fun `a talk the learner ended on purpose is not offered, but the link to the list is`() {
        val model = viewModel(talk("a", stopped = false))

        assertNull(model.state.value.continueCard)
        assertEquals(
            "a",
            model.state.value.lastTalk
                ?.id,
        )
    }

    @Test
    fun `choosing another topic or a card takes the Continue card away`() {
        val model = viewModel(talk("a", stopped = true))

        model.setTopic("My trip")
        assertNull(model.state.value.continueCard)

        model.setTopic(null)
        model.setSituation(Situation("airport", "At the airport", "Check in", "airplane"))
        assertNull(model.state.value.continueCard)
    }

    @Test
    fun `no talks, or a failed load, leave Home as it was`() {
        assertNull(viewModel().state.value.lastTalk)

        repository.conversationsResult = Outcome.Failure(TutorError.Network)
        val offline =
            HomeViewModel(
                repository,
                FakeFocusRepository(),
                FakeSettingsRepository("https://tutor.example.org/", "token"),
                ConnectionNotice(),
                FakeFeedbackRepository(),
                FakeProfileRepository(),
                FakeSessionLength(),
            )
        offline.refresh()
        assertNull(offline.state.value.continueCard)
    }
}
