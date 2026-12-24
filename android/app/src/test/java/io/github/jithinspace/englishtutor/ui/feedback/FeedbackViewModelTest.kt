package io.github.jithinspace.englishtutor.ui.feedback

import io.github.jithinspace.englishtutor.data.feedback.FeedbackKind
import io.github.jithinspace.englishtutor.data.feedback.FeedbackResult
import io.github.jithinspace.englishtutor.data.feedback.FeedbackTopic
import io.github.jithinspace.englishtutor.testing.FakeFeedbackRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedbackViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeFeedbackRepository()
    private val viewModel = FeedbackViewModel(repository)

    @Test
    fun `a rating is enough, or else a few words are needed`() {
        assertTrue(isSendable(4, ""))
        assertTrue(isSendable(5, ""))
        assertFalse(isSendable(null, "too short"))
        assertFalse(isSendable(null, "  two words "))
        assertTrue(isSendable(null, "the orb looks great"))
    }

    @Test
    fun `up to three topics can be chosen and one can be taken back`() {
        viewModel.bind(null)
        FeedbackTopic.entries.take(4).forEach(viewModel::toggleTopic)
        assertEquals(
            setOf(FeedbackTopic.Voice, FeedbackTopic.Conversation, FeedbackTopic.Design),
            viewModel.state.value.topics,
        )

        viewModel.toggleTopic(FeedbackTopic.Voice)
        viewModel.toggleTopic(FeedbackTopic.Speed)

        assertEquals(
            setOf(FeedbackTopic.Conversation, FeedbackTopic.Design, FeedbackTopic.Speed),
            viewModel.state.value.topics,
        )
    }

    @Test
    fun `feedback outside a session sends its stars and topics`() {
        viewModel.bind(null)
        viewModel.setRating(4)
        viewModel.toggleTopic(FeedbackTopic.Speed)

        viewModel.send()

        assertEquals(listOf(listOf(null, 4, "", FeedbackKind.Other)), repository.submitted)
        assertEquals(listOf(listOf(FeedbackTopic.Speed)), repository.submittedTopics)
    }

    @Test
    fun `skipped feedback sends nothing and stores nothing`() {
        viewModel.bind("s1")

        viewModel.onLeave()

        assertTrue(repository.submitted.isEmpty())
        assertEquals(FeedbackStatus.Editing, viewModel.state.value.status)
    }

    @Test
    fun `a rating tapped but not sent goes out when the learner leaves`() {
        viewModel.bind("s1")
        viewModel.setRating(4)

        viewModel.onLeave()

        assertEquals(listOf(listOf("s1", 4, "", FeedbackKind.Other)), repository.submitted)
        assertEquals(FeedbackStatus.Sent, viewModel.state.value.status)
    }

    @Test
    fun `sending a rating with words and a kind reaches the repository once`() {
        viewModel.bind("s1")
        viewModel.setRating(2)
        viewModel.setText("The reply was slow")
        viewModel.setKind(FeedbackKind.Tutor)

        viewModel.send()
        viewModel.send()

        assertEquals(listOf(listOf("s1", 2, "The reply was slow", FeedbackKind.Tutor)), repository.submitted)
        assertEquals(FeedbackStatus.Sent, viewModel.state.value.status)
    }

    @Test
    fun `feedback that cannot go out is saved and then sent with send now`() {
        repository.result = FeedbackResult.Saved
        viewModel.bind("s1")
        viewModel.setRating(3)
        viewModel.send()
        assertEquals(FeedbackStatus.Saved, viewModel.state.value.status)

        viewModel.sendNow()

        assertEquals(1, repository.flushes)
        assertEquals(FeedbackStatus.Sent, viewModel.state.value.status)
    }

    @Test
    fun `nothing is sent outside a session without a star or a few words`() {
        viewModel.bind(null)
        viewModel.toggleTopic(FeedbackTopic.Idea)
        viewModel.setText("too short")

        viewModel.send()

        assertTrue(repository.submitted.isEmpty())
    }

    @Test
    fun `outside a session the words are sent without a rating`() {
        viewModel.bind(null)
        viewModel.setText("please add a dark mode")

        viewModel.send()

        assertEquals(listOf(listOf(null, null, "please add a dark mode", FeedbackKind.Other)), repository.submitted)
    }

    @Test
    fun `dictated words are added after what is typed and stay editable`() {
        viewModel.bind("s1")
        viewModel.setText("The orb is nice")

        viewModel.appendDictation("  but too small ")

        assertEquals("The orb is nice but too small", viewModel.state.value.text)
    }

    @Test
    fun `a new session starts with a fresh form and the same session keeps its form`() {
        viewModel.bind("s1")
        viewModel.setRating(5)

        viewModel.bind("s1")
        assertEquals(5, viewModel.state.value.rating)

        viewModel.bind("s2")
        assertNull(viewModel.state.value.rating)
    }

    @Test
    fun `text is limited to 1000 characters`() {
        viewModel.bind("s1")

        viewModel.setText("a".repeat(1200))

        assertEquals(1000, viewModel.state.value.text.length)
    }
}
