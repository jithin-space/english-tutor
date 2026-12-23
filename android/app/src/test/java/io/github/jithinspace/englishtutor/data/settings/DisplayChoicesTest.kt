package io.github.jithinspace.englishtutor.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayChoicesTest {
    @Test
    fun `theme follows the phone unless the learner chose otherwise`() {
        assertEquals(ThemeChoice.System, ThemeChoice.fromWire(null))
        assertEquals(ThemeChoice.System, ThemeChoice.fromWire("nonsense"))
        assertEquals(ThemeChoice.Dark, ThemeChoice.fromWire("dark"))
        assertEquals(ThemeChoice.Light, ThemeChoice.fromWire(ThemeChoice.Light.wire))
    }

    @Test
    fun `talk button allows tap and hold unless the learner chose one`() {
        assertEquals(TalkMode.Both, TalkMode.fromWire(null))
        assertEquals(TalkMode.Tap, TalkMode.fromWire("tap"))
        assertEquals(TalkMode.Hold, TalkMode.fromWire("hold"))
    }
}
