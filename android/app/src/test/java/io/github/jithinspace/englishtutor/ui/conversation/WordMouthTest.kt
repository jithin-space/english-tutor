package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.WordTime
import io.github.jithinspace.englishtutor.ui.components.LilyMouth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lily's mouth from the word times (#287). */
class WordMouthTest {
    private val sentence =
        SayingSentence(
            "Good to see you.",
            listOf(
                WordTime("Good", 100, 500),
                WordTime("to", 700, 900),
                WordTime("see", 1_000, 1_400),
                WordTime("you.", 1_450, 1_900),
            ),
        )

    @Test
    fun `before the first word the mouth is closed`() {
        assertEquals(LilyMouth.Closed, wordMouth(sentence, 50))
    }

    @Test
    fun `the middle of a word shows a shape from its first vowel`() {
        assertEquals(LilyMouth.Oo, wordMouth(sentence, 300))
        assertEquals(LilyMouth.Ee, wordMouth(sentence, 1_200))
    }

    @Test
    fun `the start and end of a word are half open`() {
        assertEquals(LilyMouth.Half, wordMouth(sentence, 110))
        assertEquals(LilyMouth.Half, wordMouth(sentence, 495))
    }

    @Test
    fun `a pause between words is closed`() {
        assertEquals(LilyMouth.Closed, wordMouth(sentence, 600))
    }

    @Test
    fun `a smile follows the last word, then the mouth closes`() {
        assertEquals(LilyMouth.Ee, wordMouth(sentence, 2_000))
        assertEquals(LilyMouth.Closed, wordMouth(sentence, 2_400))
    }

    @Test
    fun `without word times there is no word mouth`() {
        assertNull(wordMouth(SayingSentence("Good to see you."), 300))
    }
}
