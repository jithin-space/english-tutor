package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.Opening
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.Suggestion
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

    private val resume = Suggestion("a12", "roleplay", "Client call", "You stopped halfway", "And what is your price?")
    private val step = Suggestion("s1", "topic", "Articles", "Often wrong")

    @Test
    fun `shows Lily's suggestion and its note once the server answers`() {
        repository.openingResult = Outcome.Success(Opening(resume, "I moved Past tense to this week's focus."))
        val model = viewModel()

        model.refresh()

        assertEquals(resume, model.state.value.suggestion)
        assertEquals("I moved Past tense to this week's focus.", model.state.value.openingNote)
        assertTrue("opening the app starts nothing", repository.startTopics.isEmpty())
    }

    @Test
    fun `keeps today's Start button when the call fails or there is nothing to suggest`() {
        val model = viewModel()
        repository.openingResult = Outcome.Failure(TutorError.ConsentRequired)
        model.refresh()
        val failed = model.state.value.suggestion

        repository.openingResult = Outcome.Success(Opening(null, null))
        model.refresh()

        assertNull(failed)
        assertNull(model.state.value.suggestion)
    }

    @Test
    fun `a reload that fails keeps the suggestion that is shown`() {
        repository.openingResult = Outcome.Success(Opening(resume, null))
        val model = viewModel()
        model.refresh()

        repository.openingResult = Outcome.Failure(TutorError.Network)
        model.refresh()

        assertEquals(resume, model.state.value.suggestion)
    }

    @Test
    fun `a slow server does not hold Home back`() {
        repository.openingGate = CompletableDeferred()
        repository.openingResult = Outcome.Success(Opening(resume, null))
        val model = viewModel()

        model.refresh()
        mainDispatcher.dispatcher.scheduler.advanceTimeBy(3_100)

        assertNull(model.state.value.suggestion)
    }

    @Test
    fun `Not now brings the Start button back and the same suggestion stays away`() {
        repository.openingResult = Outcome.Success(Opening(resume, "A note."))
        val model = viewModel()
        model.refresh()

        model.dismissSuggestion()
        model.refresh()

        assertNull(model.state.value.suggestion)
        assertNull(model.state.value.openingNote)
    }

    @Test
    fun `a different suggestion after Not now is shown, and a told note is not told again`() {
        repository.openingResult = Outcome.Success(Opening(resume, "A note."))
        val model = viewModel()
        model.refresh()
        model.dismissSuggestion()

        repository.openingResult = Outcome.Success(Opening(step, "A note."))
        model.refresh()

        assertEquals(step, model.state.value.suggestion)
        assertNull("the note was told already", model.state.value.openingNote)
    }

    @Test
    fun `a note is not shown without a suggestion`() {
        repository.openingResult = Outcome.Success(Opening(null, "A note."))
        val model = viewModel()

        model.refresh()

        assertNull(model.state.value.openingNote)
    }
}
