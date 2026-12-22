package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordDiffTest {
    private fun List<DiffWord>.changed() = filter { it.changed }.map { it.text }

    @Test
    fun `marks only the words that differ`() {
        val diff = wordDiff("Yesterday I go to Kochi", "Yesterday I went to Kochi")

        assertEquals(listOf("go"), diff.said.changed())
        assertEquals(listOf("went"), diff.better.changed())
        assertEquals(5, diff.said.size)
    }

    @Test
    fun `an added word is marked on the better side only`() {
        val diff = wordDiff("I saw movie", "I saw the movie")

        assertTrue(diff.said.changed().isEmpty())
        assertEquals(listOf("the"), diff.better.changed())
    }

    @Test
    fun `case and punctuation do not count as a change`() {
        val diff = wordDiff("it's fine.", "It's fine")

        assertTrue(diff.said.changed().isEmpty())
        assertTrue(diff.better.changed().isEmpty())
    }

    @Test
    fun `identical or empty lines mark nothing`() {
        assertTrue(wordDiff("same words", "same words").better.changed().isEmpty())
        val empty = wordDiff("", "")
        assertTrue(empty.said.isEmpty() && empty.better.isEmpty())
    }
}
