package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.data.Opening
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Home's main card and "More ideas" (#286): the first idea is the main card, a tap swaps, nothing starts. */
class HomeIdeasTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()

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

    private val first = Idea("a", "Client call", "You stopped halfway", "brief", "resume")
    private val second = Idea("b", "Articles", "Often wrong", "book", "step")
    private val third = Idea("c:cafe", "At a cafe", "A new situation", "coffee", "card")

    @Test
    fun `the first idea is the main card and the others are more ideas`() {
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(first, second, third)))
        val model = viewModel()

        model.refresh()

        assertEquals(first, model.state.value.main)
        assertEquals(listOf(second, third), model.state.value.moreIdeas)
    }

    @Test
    fun `a tap on a more idea swaps it with the main card and starts nothing`() {
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(first, second, third)))
        val model = viewModel()
        model.refresh()

        model.swapIdea("c:cafe")

        assertEquals(third, model.state.value.main)
        assertEquals(listOf(first, second), model.state.value.moreIdeas)
        assertTrue(repository.startTopics.isEmpty())
    }

    @Test
    fun `an unknown id changes nothing and fewer ideas show fewer cards`() {
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(first)))
        val model = viewModel()
        model.refresh()

        model.swapIdea("nope")

        assertEquals(first, model.state.value.main)
        assertTrue(
            model.state.value.moreIdeas
                .isEmpty(),
        )
    }

    @Test
    fun `no ideas means no main card`() {
        repository.openingResult = Outcome.Success(Opening(null, null))
        val model = viewModel()

        model.refresh()

        assertNull(model.state.value.main)
    }

    @Test
    fun `choosing in the Change list replaces the suggestions with the chosen topic`() {
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(first, second)))
        val model = viewModel()
        model.refresh()

        model.setTopic("Meetings at work")

        assertNull(model.state.value.main)
        assertEquals("Meetings at work", model.state.value.topic)
    }

    @Test
    fun `every icon key of the server has its own picture and an unknown one a neutral one`() {
        val keys = listOf("brief", "people", "spark", "clock", "bank", "sun", "book", "plane", "coffee", "chat")
        assertEquals(keys.size, keys.map(::ideaIcon).toSet().size)
        assertEquals(ideaIcon("spark"), ideaIcon("rocket"))
    }
}
