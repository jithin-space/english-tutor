package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.WordTime
import io.github.jithinspace.englishtutor.data.api.StreamLineDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The word being said (#292): from the server's times, with the sentence as the fallback. */
class SayingSentenceTest {
    private val times =
        listOf(
            WordTime("Nice", 0, 300),
            WordTime("to", 350, 450),
            WordTime("meet", 500, 800),
            WordTime("you.", 850, 1200),
        )
    private val sentence = SayingSentence("Nice to meet you.", times)

    @Test
    fun `the word being said follows the position`() {
        assertEquals(
            -1,
            SayingSentence("Nice to meet you.", times.map { it.copy(startMs = it.startMs + 100) }).current(50),
        )
        assertEquals(0, sentence.current(0))
        assertEquals(0, sentence.current(320))
        assertEquals(2, sentence.current(600))
        assertEquals(3, sentence.current(5_000))
    }

    @Test
    fun `times that line up with the words give a tint word by word`() {
        assertTrue(sentence.byWord)
        assertEquals(listOf("Nice", "to", "meet", "you."), sentence.words)
    }

    @Test
    fun `without times, or with a different number of words, the whole sentence is tinted`() {
        assertFalse(SayingSentence("Nice to meet you.").byWord)
        assertFalse(SayingSentence("Nice to meet you, Sam.", times).byWord)
        assertEquals(-1, SayingSentence("Nice to meet you.").current(600))
    }

    @Test
    fun `the audio line carries the word times`() {
        val line =
            Json { ignoreUnknownKeys = true }.decodeFromString<StreamLineDto>(
                """{"type":"audio","index":0,"words":[{"word":"Hi","start_ms":10,"end_ms":200}]}""",
            )

        assertEquals(1, line.words.size)
        assertEquals(10, line.words[0].startMs)
        assertEquals(200, line.words[0].endMs)
        assertTrue(Json.decodeFromString<StreamLineDto>("""{"type":"audio","index":1}""").words.isEmpty())
    }
}
