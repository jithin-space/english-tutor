package io.github.jithinspace.englishtutor.ui.past

import io.github.jithinspace.englishtutor.data.Conversation
import io.github.jithinspace.englishtutor.data.ConversationPage
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PastConversationsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()

    private fun talk(
        id: String,
        day: Int,
    ) = Conversation(id, "Topic $id", Instant.parse("2026-12-%02dT10:00:00Z".format(day)), 5f, 40, false, null, null)

    private fun build(vararg items: Conversation): PastConversationsViewModel {
        repository.conversationsResult = Outcome.Success(ConversationPage(items.toList(), null))
        return PastConversationsViewModel(
            repository,
        ).also { it.deleteScope = CoroutineScope(mainDispatcher.dispatcher) }
    }

    @Test
    fun `the list loads and an empty one is the empty state`() {
        val full = build(talk("a", 20))
        assertEquals(
            listOf("a"),
            full.state.value.items
                .map { it.id },
        )
        assertTrue(!full.state.value.isEmpty)

        assertTrue(build().state.value.isEmpty)
    }

    @Test
    fun `a failed load says so and retry loads again`() {
        repository.conversationsResult = Outcome.Failure(TutorError.Network)
        val model = PastConversationsViewModel(repository)
        assertEquals(PastProblem.LoadFailed, model.state.value.problem)

        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk("a", 20)), null))
        model.load()

        assertNull(model.state.value.problem)
        assertEquals(1, model.state.value.items.size)
    }

    @Test
    fun `the next page is asked with the cursor and joins the list without repeats`() {
        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk("a", 20)), "cursor-1"))
        val model = PastConversationsViewModel(repository)
        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk("a", 20), talk("b", 10)), null))

        model.loadMore()

        assertEquals(listOf(null, "cursor-1"), repository.conversationPagesAsked)
        assertEquals(
            listOf("a", "b"),
            model.state.value.items
                .map { it.id },
        )
        model.loadMore()
        assertEquals(2, repository.conversationPagesAsked.size)
    }

    @Test
    fun `a failed next page keeps the rows and offers try again, which asks again`() {
        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk("a", 20)), "cursor-1"))
        val model = PastConversationsViewModel(repository)
        repository.conversationsResult = Outcome.Failure(TutorError.Network)

        model.loadMore()

        assertTrue(model.state.value.moreFailed)
        assertEquals(1, model.state.value.items.size)
        repository.conversationsResult = Outcome.Success(ConversationPage(listOf(talk("b", 10)), null))
        model.loadMore()
        assertEquals(
            listOf("a", "b"),
            model.state.value.items
                .map { it.id },
        )
        assertTrue(!model.state.value.moreFailed)
    }

    @Test
    fun `a delete takes the row away at once and reaches the server after eight seconds`() =
        runTest(mainDispatcher.dispatcher) {
            val model = build(talk("a", 20), talk("b", 10))

            model.delete(
                model.state.value.items
                    .first(),
            )

            assertEquals(
                listOf("b"),
                model.state.value.items
                    .map { it.id },
            )
            assertEquals(
                "a",
                model.state.value.undoable
                    ?.id,
            )
            assertTrue(repository.deletedConversations.isEmpty())
            advanceTimeBy(UNDO_MILLIS + 1)
            assertEquals(listOf("a"), repository.deletedConversations)
            assertNull(model.state.value.undoable)
        }

    @Test
    fun `undo puts the row back in date order and nothing reaches the server`() =
        runTest(mainDispatcher.dispatcher) {
            val model = build(talk("a", 20), talk("b", 10))
            model.delete(
                model.state.value.items
                    .first(),
            )

            model.undo()
            advanceTimeBy(UNDO_MILLIS * 2)

            assertEquals(
                listOf("a", "b"),
                model.state.value.items
                    .map { it.id },
            )
            assertTrue(repository.deletedConversations.isEmpty())
        }

    @Test
    fun `a refused delete brings the row back and says so`() =
        runTest(mainDispatcher.dispatcher) {
            val model = build(talk("a", 20))
            repository.deleteConversationResult = Outcome.Failure(TutorError.Server(404, null))

            model.delete(
                model.state.value.items
                    .first(),
            )
            model.flushDelete()

            assertEquals(
                listOf("a"),
                model.state.value.items
                    .map { it.id },
            )
            assertEquals(PastProblem.DeleteFailed, model.state.value.problem)
        }

    @Test
    fun `a second delete sends the first at once`() =
        runTest(mainDispatcher.dispatcher) {
            val model = build(talk("a", 20), talk("b", 10))

            model.delete(model.state.value.items[0])
            model.delete(model.state.value.items[0])

            assertEquals(listOf("a"), repository.deletedConversations)
            assertEquals(
                "b",
                model.state.value.undoable
                    ?.id,
            )
        }
}
