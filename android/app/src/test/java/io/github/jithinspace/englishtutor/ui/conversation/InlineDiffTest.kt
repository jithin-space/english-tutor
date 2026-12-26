package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "A better way" card on the Summary shows the learner's own sentence with the changes marked in line. */
private const val VERY_DIFFERENT = "Yesterday me go market buy many thing."
private const val VERY_DIFFERENT_BETTER = "Yesterday I went to the market to buy many things."

class InlineDiffTest {
    private fun inline(
        said: String,
        better: String,
    ) = inlineDiff(wordDiff(said, better)).joinToString(" ") {
        when (it.kind) {
            InlineKind.Same -> it.text
            InlineKind.Wrong -> "~${it.text}~"
            InlineKind.Right -> "*${it.text}*"
        }
    }

    @Test
    fun `a wrong word is struck and the right one follows it`() {
        assertEquals(
            "I ~go~ *went* to the market yesterday.",
            inline("I go to the market yesterday.", "I went to the market yesterday."),
        )
    }

    @Test
    fun `a wrong article is struck and the right one follows`() {
        assertEquals("She bought ~a~ *the* new phone.", inline("She bought a new phone.", "She bought the new phone."))
    }

    @Test
    fun `a missing word is only added`() {
        assertEquals("I *will* ask.", inline("I ask.", "I will ask."))
    }

    @Test
    fun `a small change stays in one sentence, a big one shows both`() {
        assertFalse(differsALot(wordDiff("I go to the market yesterday.", "I went to the market yesterday.")))
        assertTrue(
            differsALot(
                wordDiff(
                    "Yesterday me go market buy many thing.",
                    "Yesterday I went to the market to buy many things.",
                ),
            ),
        )
    }
}
