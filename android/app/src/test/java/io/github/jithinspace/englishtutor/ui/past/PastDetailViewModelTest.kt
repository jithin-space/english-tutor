package io.github.jithinspace.englishtutor.ui.past

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.ConversationDetail
import io.github.jithinspace.englishtutor.data.ConversationMessage
import io.github.jithinspace.englishtutor.data.ConversationPage
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeSummarySource
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** One past conversation (#304): its words, a conversation that is gone, and a delete asked for from its page. */
class PastDetailViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val talk =
        Conversation("a1", "Ordering coffee", Instant.parse("2026-12-23T18:40:00Z"), 4f, 38, false, null, null)

    private val summaries =
        FakeSummarySource(repository).also { it.statuses.add(Outcome.Failure(TutorError.SessionGone)) }

    private fun model() = PastDetailViewModel(repository, summaries, SavedStateHandle(mapOf(PAST_ID_ARG to "a1")))

    @Test
    fun `the words of the conversation load`() {
        repository.conversationResult =
            Outcome.Success(
                ConversationDetail(
                    talk,
                    listOf(ConversationMessage(false, "Hi!"), ConversationMessage(true, "Hello.")),
                ),
            )

        val state = model().state.value

        assertEquals(listOf(false, true), state.detail?.messages?.map { it.fromLearner })
        assertNull(state.problem)
    }

    @Test
    fun `a conversation that is gone says so, any other failure can be tried again`() {
        repository.conversationResult = Outcome.Failure(TutorError.SessionGone)
        assertEquals(DetailProblem.Gone, model().state.value.problem)

        repository.conversationResult = Outcome.Failure(TutorError.Network)
        val model = model()
        assertEquals(DetailProblem.LoadFailed, model.state.value.problem)
        repository.conversationResult = Outcome.Success(ConversationDetail(talk, emptyList()))
        model.load()
        assertNull(model.state.value.problem)
    }

    @Test
    fun `a delete asked for by id deletes that row`() {
        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk), null))
        val list = PastConversationsViewModel(repository)

        list.deleteById("a1")

        assertEquals(emptyList<Conversation>(), list.state.value.items)
        assertEquals(listOf("a1"), repository.deletedConversations)
        assertTrue(list.state.value.deleted)
    }

    @Test
    fun `a delete asked for by id still goes out when the list has not loaded`() {
        repository.conversationsResult = Outcome.Failure(TutorError.Network)
        val list = PastConversationsViewModel(repository)

        list.deleteById("a1")

        assertEquals(listOf("a1"), repository.deletedConversations)
        assertTrue(list.state.value.deleted)
    }
}
