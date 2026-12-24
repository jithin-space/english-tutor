package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Idea
import io.github.jithinspace.englishtutor.data.Opening
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.FakeFocusRepository
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.FakeSessionLength
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Home's suggestion from Lily (GET /opening): shown when there is one, never blocks Start, never starts alone. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeOpeningTest {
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

    private val resume = Idea("a12", "Client call", "You stopped halfway", "brief", "resume")
    private val step = Idea("s1", "Articles", "Often wrong", "book", "step")

    @Test
    fun `shows Lily's idea and its note once the server answers`() {
        repository.openingResult =
            Outcome.Success(Opening(null, "I moved Past tense to this week's focus.", listOf(resume)))
        val model = viewModel()

        model.refresh()

        assertEquals(resume, model.state.value.main)
        assertEquals("I moved Past tense to this week's focus.", model.state.value.openingNote)
        assertTrue("opening the app starts nothing", repository.startTopics.isEmpty())
    }

    @Test
    fun `keeps today's Start card when the call fails or there is nothing to suggest`() {
        val model = viewModel()
        repository.openingResult = Outcome.Failure(TutorError.ConsentRequired)
        model.refresh()
        val failed = model.state.value.main

        repository.openingResult = Outcome.Success(Opening(null, null))
        model.refresh()

        assertNull(failed)
        assertNull(model.state.value.main)
    }

    @Test
    fun `a reload that fails keeps the ideas that are shown`() {
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(resume)))
        val model = viewModel()
        model.refresh()

        repository.openingResult = Outcome.Failure(TutorError.Network)
        model.refresh()

        assertEquals(resume, model.state.value.main)
    }

    @Test
    fun `a slow server does not hold Home back`() {
        repository.openingGate = CompletableDeferred()
        repository.openingResult = Outcome.Success(Opening(null, null, listOf(resume)))
        val model = viewModel()

        model.refresh()
        mainDispatcher.dispatcher.scheduler.advanceTimeBy(3_100)

        assertNull(model.state.value.main)
    }

    @Test
    fun `a told note is not told again`() {
        repository.openingResult = Outcome.Success(Opening(null, "A note.", listOf(resume)))
        val model = viewModel()
        model.refresh()
        model.noteTold()

        repository.openingResult = Outcome.Success(Opening(null, "A note.", listOf(step)))
        model.refresh()

        assertEquals(step, model.state.value.main)
        assertNull("the note was told already", model.state.value.openingNote)
    }

    @Test
    fun `a note is not shown without an idea`() {
        repository.openingResult = Outcome.Success(Opening(null, "A note."))
        val model = viewModel()

        model.refresh()

        assertNull(model.state.value.openingNote)
    }
}
