package io.github.jithinspace.englishtutor.ui.welcome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NameRuleTest {
    @Test
    fun `letters of any script with accents, spaces, hyphen, apostrophe and full stop are fine`() {
        listOf(
            "Jithin",
            "Anne-Marie O'Neil",
            "A. R. Rahman",
            "José Ñandú",
            "ജിതിൻ തങ്കച്ചൻ",
            "रवि कुमार",
            "O\u2019Brien",
        ).forEach {
            assertNull(it, nameProblem(it))
            assertTrue(it, isValidName(it))
        }
    }

    @Test
    fun `digits, symbols and emoji cannot be spoken`() {
        listOf("Jithin2", "Jit_hin", "Asha 😀", "a@b", "R2D2", "Meera!").forEach {
            assertEquals(it, NameProblem.NotLetters, nameProblem(it))
            assertFalse(it, isValidName(it))
        }
    }

    @Test
    fun `a name needs at least one letter and at most 40 characters`() {
        assertFalse(isValidName(""))
        assertFalse(isValidName("   "))
        assertFalse(isValidName("..."))
        assertTrue(isValidName("a".repeat(40)))
        assertEquals(NameProblem.TooLong, nameProblem("a".repeat(41)))
        assertFalse(isValidName("a".repeat(41)))
    }

    @Test
    fun `an empty name shows no message, only a grey Continue`() {
        assertNull(nameProblem(""))
    }

    @Test
    fun `Continue stays off for a name with a digit and the message shows`() {
        val state = WelcomeUiState(name = "Asha2")

        assertFalse(state.canContinue)
        assertEquals(NameProblem.NotLetters, state.nameProblem)
        assertTrue(WelcomeUiState(name = "Asha").canContinue)
    }
}
