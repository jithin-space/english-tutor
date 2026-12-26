package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.ui.graphics.Color
import io.github.jithinspace.englishtutor.data.ErrorNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words of a correction card: what is struck, what is bold, and the two-sentence form. */
private const val SAID = "Yesterday me go market buy many thing."
private const val BETTER = "Yesterday I went to the market to buy many things."

class CorrectionCardTest {
    private val ink = Color.White
    private val grey = Color.Gray

    @Test
    fun `a small fix is one sentence with the wrong word struck and the right one bold`() {
        val body = correctionBody(ErrorNote("Past tense", "I go to the market.", "I went to the market."), ink, grey)

        assertEquals("I go went to the market.", body.text)
        assertEquals(2, body.spanStyles.size)
    }

    @Test
    fun `a very different sentence shows both, one under the other`() {
        val body =
            correctionBody(
                ErrorNote(
                    "Word order",
                    "Yesterday me go market buy many thing.",
                    "Yesterday I went to the market to buy many things.",
                ),
                ink,
                grey,
            )

        assertTrue(body.text.contains("\n"))
        assertTrue(body.text.endsWith("many things."))
    }
}
