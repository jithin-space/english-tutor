package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class ReplySplitTest {
    @Test
    fun oneSentenceHasNothingBeforeIt() {
        assertEquals("" to "What did you do today?", splitReply("What did you do today?"))
    }

    @Test
    fun theLastSentenceIsSeparated() {
        assertEquals(
            "That sounds nice. I like trains." to "Where did you go?",
            splitReply("That sounds nice. I like trains. Where did you go?"),
        )
    }

    @Test
    fun trailingSpaceAndQuotesAreHandled() {
        assertEquals("Good!" to "Tell me more? ".trim(), splitReply("Good! Tell me more? "))
    }

    @Test
    fun textStillArrivingWithoutAnEndStaysWhole() {
        assertEquals("" to "That sounds", splitReply("That sounds"))
    }
}
