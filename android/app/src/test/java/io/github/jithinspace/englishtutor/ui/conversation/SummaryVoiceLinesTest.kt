package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryLine
import io.github.jithinspace.englishtutor.data.SummaryPart
import org.junit.Assert.assertEquals
import org.junit.Test

/** Voice rule (Jithin, 26 Dec): on the Summary she reads one short headline line, not the whole page. */
class SummaryVoiceLinesTest {
    private fun summary(vararg lines: SummaryLine) =
        SessionSummary("Good.", emptyList(), emptyList(), emptyList(), spoken = lines.toList())

    @Test
    fun `only the headline is read`() {
        val result =
            summary(
                SummaryLine("You spoke clearly.", SummaryPart.HowItWent, null),
                SummaryLine("Fix articles.", SummaryPart.WorthFixing, null),
                SummaryLine("Practise articles next.", SummaryPart.NextStep, SummaryAction.PractiseNext),
            ).shownLines

        assertEquals(listOf("You spoke clearly."), result.map { it.text })
    }

    @Test
    fun `without a headline part the first line without a part is read`() {
        val result =
            summary(
                SummaryLine("Nice work today.", null, null),
                SummaryLine("Practise articles next.", SummaryPart.NextStep, SummaryAction.PractiseNext),
            ).shownLines

        assertEquals(listOf("Nice work today."), result.map { it.text })
    }

    @Test
    fun `nothing to say is silent`() {
        assertEquals(emptyList<SummaryLine>(), summary().shownLines)
    }
}
