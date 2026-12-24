package io.github.jithinspace.englishtutor.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Erase sheet turns on only for the typed word (option A6). */
class EraseWordTest {
    @Test
    fun `the word turns it on, with or without capitals and spaces around it`() {
        assertTrue(isEraseWord("ERASE"))
        assertTrue(isEraseWord("erase"))
        assertTrue(isEraseWord("  Erase "))
    }

    @Test
    fun `anything else keeps it off`() {
        assertFalse(isEraseWord(""))
        assertFalse(isEraseWord("ERAS"))
        assertFalse(isEraseWord("erase everything"))
        assertFalse(isEraseWord("yes"))
    }
}
