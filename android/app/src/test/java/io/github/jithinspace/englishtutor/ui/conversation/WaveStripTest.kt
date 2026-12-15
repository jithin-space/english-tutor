package io.github.jithinspace.englishtutor.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveStripTest {
    @Test
    fun `silence is a 4 dp bar and full level is 48 dp`() {
        assertEquals(4f, barHeightDp(0f), 0.001f)
        assertEquals(48f, barHeightDp(1f), 0.001f)
    }

    @Test
    fun `half level is 26 dp and levels outside 0 to 1 are clamped`() {
        assertEquals(26f, barHeightDp(0.5f), 0.001f)
        assertEquals(48f, barHeightDp(3f), 0.001f)
        assertEquals(4f, barHeightDp(-1f), 0.001f)
    }
}
