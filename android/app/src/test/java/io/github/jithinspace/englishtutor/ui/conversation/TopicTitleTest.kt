package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

/** The topic row (practice start spec): a capital first letter, and nothing when the tutor picks. */
class TopicTitleTest {
    @Test
    fun `the learner's own topic starts with a capital`() {
        assertEquals("My trip to Kochi", topicTitle("my trip to Kochi"))
    }

    @Test
    fun `no topic gives an empty row text`() {
        assertEquals("", topicTitle(null))
    }
}
