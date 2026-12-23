package io.github.jithinspace.englishtutor.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PatternLabelTest {
    @Test
    fun `known codes become plain names whatever the case`() {
        assertEquals("Question word order", patternLabel("question_word_order"))
        assertEquals("Plurals and countability", patternLabel("plurals_and_countability"))
        assertEquals("Word choice", patternLabel("WORD_CHOICE"))
    }

    @Test
    fun `an unknown code gets spaces and a capital`() {
        assertEquals("Some new thing", patternLabel("some_new_thing"))
        assertEquals("Idioms", patternLabel("IDIOMS"))
    }

    @Test
    fun `text that is already a name is kept`() {
        assertEquals("Use the past tense", patternLabel("Use the past tense"))
        assertEquals("", patternLabel(""))
    }
}
