package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class EarlierTurnsTest {
    @Test
    fun `the earlier view keeps every turn in order and drops a turn with no words heard`() {
        val messages =
            listOf(
                ChatMessage.Tutor(0, "Hi!", null),
                ChatMessage.Learner(1, "", emptyList()),
                ChatMessage.Tutor(2, "Say it again?", null),
                ChatMessage.Learner(3, "I goed home", emptyList()),
                ChatMessage.TopicChange(4, "Travel"),
            )

        assertEquals(listOf(0L, 2L, 3L, 4L), earlierTurns(messages).map { it.id })
    }
}
