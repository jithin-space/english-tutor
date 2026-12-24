package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The Summary header and the next-step button (summary spec v4). */
class SummaryHeaderTest {
    private fun summary(
        focusNext: List<String> = emptyList(),
        focusTitles: List<String> = emptyList(),
    ) = SessionSummary("", emptyList(), emptyList(), focusNext, focusTitles)

    @Test
    fun `the first sentence is split from the rest`() {
        assertEquals(
            "Nice work, Asha." to "You gave your opinion clearly.",
            firstSentence("Nice work, Asha. You gave your opinion clearly."),
        )
    }

    @Test
    fun `one sentence has no rest`() {
        assertEquals("Lovely talk!" to "", firstSentence("  Lovely talk! "))
        assertEquals("No full stop here" to "", firstSentence("No full stop here"))
    }

    @Test
    fun `the next step practises the first focus title`() {
        val titles = summary(listOf("Add a reason after each answer."), listOf("Give longer answers"))

        assertEquals("Give longer answers", firstFocusTitle(titles))
    }

    @Test
    fun `without a title the first words of the tip are used, and with no focus there is no practise button`() {
        assertEquals("Add a reason", firstFocusTitle(summary(listOf("Add a reason after each answer."))))
        assertNull(firstFocusTitle(summary()))
    }
}
