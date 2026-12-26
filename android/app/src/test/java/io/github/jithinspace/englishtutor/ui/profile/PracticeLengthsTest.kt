package io.github.jithinspace.englishtutor.ui.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Only 5, 10 and 15 minutes are offered (Jithin, 26 Dec): longer saved goals show as 15. */
class PracticeLengthsTest {
    @Test
    fun `only five, ten and fifteen are offered`() {
        assertEquals(listOf(5, 10, 15), DAILY_TARGETS)
    }

    @Test
    fun `a longer saved goal shows as fifteen, the others stay, and no goal stays none`() {
        assertEquals(15, shownTarget(60))
        assertEquals(15, shownTarget(20))
        assertEquals(10, shownTarget(10))
        assertEquals(5, shownTarget(5))
        assertNull(shownTarget(null))
    }
}
