package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Idea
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

/** The Change window's situation cards on Home: loaded when offered, chosen replaces the topic, never starts alone. */
class HomeSituationTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val airport = Situation("airport", "At the airport", "Check in for a flight", "airplane")

    private fun viewModel() =
        HomeViewModel(
            repository,
            FakeFocusRepository(),
            FakeSettingsRepository("https://tutor.example.org/", "token"),
            ConnectionNotice(),
            FakeFeedbackRepository(),
            FakeProfileRepository(),
            FakeSessionLength(),
        )

    @Test
    fun `the cards load with Home and a failed load leaves none`() {
        repository.situationsResult = Outcome.Success(listOf(airport))
        val model = viewModel()
        model.refresh()
        assertEquals(listOf(airport), model.state.value.situations)

        repository.situationsResult = Outcome.Failure(TutorError.Network)
        val offline = viewModel()
        offline.refresh()
        assertEquals(emptyList<Situation>(), offline.state.value.situations)
    }

    @Test
    fun `choosing a card replaces the topic and the ideas, and starts nothing`() {
        val model = viewModel()
        model.setTopic("My trip")
        model.setSituation(airport)

        assertEquals(airport, model.state.value.situation)
        assertNull(model.state.value.topic)
        assertEquals(emptyList<Idea>(), model.state.value.ideas)
        assertEquals("c:airport", airport.suggestionId)
        assertEquals(emptyList<String?>(), repository.startTopics)
    }

    @Test
    fun `choosing a topic or the tutor's pick afterwards drops the card`() {
        val model = viewModel()
        model.setSituation(airport)

        model.setTopic(null)

        assertNull(model.state.value.situation)
    }
}
