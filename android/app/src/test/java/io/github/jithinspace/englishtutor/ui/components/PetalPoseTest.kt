package io.github.jithinspace.englishtutor.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PetalPoseTest {
    @Test
    fun `listening petals open from 36 to 46 degrees with the mic level`() {
        assertEquals(36f, listeningAngle(0f), 0.001f)
        assertEquals(41f, listeningAngle(0.5f), 0.001f)
        assertEquals(46f, listeningAngle(1f), 0.001f)
    }

    @Test
    fun `a level outside 0 to 1 is held to the range`() {
        assertEquals(36f, listeningAngle(-3f), 0.001f)
        assertEquals(46f, listeningAngle(7f), 0.001f)
    }

    @Test
    fun `reduced motion has one fixed pose for each state`() {
        assertEquals(32f, restingAngle(OrbState.Idle), 0.001f)
        assertEquals(40f, restingAngle(OrbState.Listening), 0.001f)
        assertEquals(12f, restingAngle(OrbState.Thinking), 0.001f)
        assertEquals(14f, restingAngle(OrbState.Speaking), 0.001f)
    }
}
