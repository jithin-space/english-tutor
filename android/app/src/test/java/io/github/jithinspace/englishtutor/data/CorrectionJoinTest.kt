package io.github.jithinspace.englishtutor.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** "you., not you know" must read "you, not you know": the end marks are cut off both sides before joining. */
class CorrectionJoinTest {
    @Test
    fun `a final full stop, comma, bang or question mark is cut from both sides`() {
        val correction = Correction(original = "you know?", corrected = "you.", explanation = "")

        assertEquals("you", correction.correctedForJoin)
        assertEquals("you know", correction.originalForJoin)
        assertEquals("you, not you know", "${correction.correctedForJoin}, not ${correction.originalForJoin}")
    }

    @Test
    fun `marks inside the words stay and words without end marks are unchanged`() {
        val correction = Correction(original = "it's good, yes", corrected = "It is good, yes!", explanation = "")

        assertEquals("It is good, yes", correction.correctedForJoin)
        assertEquals("it's good, yes", correction.originalForJoin)
    }
}
