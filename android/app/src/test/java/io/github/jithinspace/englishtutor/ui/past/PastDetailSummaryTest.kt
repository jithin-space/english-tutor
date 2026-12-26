package io.github.jithinspace.englishtutor.ui.past

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.ConversationDetail
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** An opened past talk shows its saved summary above the words, and quietly leaves it out when there is none. */
class PastDetailSummaryTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val summaries = FakeSummarySource(repository)

    init {
        val talk = Conversation("a1", "Coffee", Instant.parse("2026-12-23T18:40:00Z"), 4f, 38, false, null, null)
        repository.conversationResult = Outcome.Success(ConversationDetail(talk, emptyList()))
    }

    private fun model() = PastDetailViewModel(repository, summaries, SavedStateHandle(mapOf(PAST_ID_ARG to "a1")))

    @Test
    fun `a saved summary is loaded with the talk`() {
        val saved =
            SessionSummary(
                summary = "Nice work.",
                strengths = emptyList(),
                errors = emptyList(),
                focusNext = listOf("Use the past tense for stories."),
            )
        summaries.statuses.add(Outcome.Success(SummaryStatus.Ready(saved)))

        val state = model().state.value

        assertNotNull(state.summary)
        assertEquals("Nice work.", state.summary?.summary)
    }

    @Test
    fun `a talk without a saved summary shows the words alone`() {
        summaries.statuses.add(Outcome.Failure(TutorError.SessionGone))

        val state = model().state.value

        assertNull(state.summary)
        assertNotNull(state.detail)
    }
}
