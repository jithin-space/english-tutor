package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Listen first" (#256): hidden only while she speaks, only until "Show words", only when it is on. */
class ListenFirstTest {
    @Test
    fun `hidden while she speaks when it is on`() {
        assertTrue(hidesReply(listenFirst = true, speaking = true, revealed = false))
    }

    @Test
    fun `shown once the learner taps Show words`() {
        assertFalse(hidesReply(listenFirst = true, speaking = true, revealed = true))
    }

    @Test
    fun `shown when she has finished, so the learner can read before answering`() {
        assertFalse(hidesReply(listenFirst = true, speaking = false, revealed = false))
    }

    @Test
    fun `never hidden when it is off`() {
        assertFalse(hidesReply(listenFirst = false, speaking = true, revealed = false))
    }
}
