package io.github.jithinspace.englishtutor.data.topic

import io.github.jithinspace.englishtutor.testing.FakeRecentTopics
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTopicsTest {
    @Test
    fun `a topic is one clean line of at most 80 characters`() {
        assertEquals("my trip to Kochi", cleanTopic("  my   trip\nto Kochi \n"))
        assertEquals(MAX_TOPIC_CHARS, cleanTopic("x".repeat(200)).length)
        assertEquals("", cleanTopic("   \n "))
    }

    @Test
    fun `recent topics keep the newest first, without repeats, at most five`() =
        runTest {
            val recent = FakeRecentTopics()
            listOf("a", "b", "c", "d", "e", "f").forEach { recent.add(it) }
            recent.add("C")

            assertEquals(listOf("C", "f", "e", "d", "b"), recent.topics.first())
        }

    @Test
    fun `a topic can be removed`() =
        runTest {
            val recent = FakeRecentTopics()
            recent.add("a")
            recent.add("b")
            recent.remove("a")

            assertEquals(listOf("b"), recent.topics.first())
        }
}
