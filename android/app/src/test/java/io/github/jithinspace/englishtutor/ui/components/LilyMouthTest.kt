package io.github.jithinspace.englishtutor.ui.components

import io.github.jithinspace.englishtutor.audio.loudness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LilyMouthTest {
    @Test
    fun `quiet audio keeps the mouth at rest`() {
        assertEquals(LilyMouth.Neutral, mouthFor(0f, 0))
        assertEquals(LilyMouth.Neutral, mouthFor(0.05f, 3))
    }

    @Test
    fun `soft audio rounds the mouth`() {
        assertEquals(LilyMouth.Oo, mouthFor(0.1f, 0))
    }

    @Test
    fun `medium audio alternates ee and ah`() {
        assertEquals(LilyMouth.Ee, mouthFor(0.3f, 0))
        assertEquals(LilyMouth.Ah, mouthFor(0.3f, 1))
    }

    @Test
    fun `loud audio opens the mouth`() {
        assertEquals(LilyMouth.Ah, mouthFor(0.9f, 0))
        assertEquals(LilyMouth.Ah, mouthFor(0.9f, 1))
    }

    @Test
    fun `blink delay stays in range`() {
        val random = Random(1)
        repeat(50) {
            val delay = nextBlinkDelay(random)
            assertTrue(delay in LilyFaceMotion.BLINK_MIN_MS..LilyFaceMotion.BLINK_MAX_MS)
        }
    }

    @Test
    fun `silent waveform has no loudness and a loud one is capped at one`() {
        assertEquals(0f, loudness(ByteArray(8) { 128.toByte() }), 0f)
        assertEquals(0f, loudness(ByteArray(0)), 0f)
        assertEquals(1f, loudness(ByteArray(8) { if (it % 2 == 0) 0 else 255.toByte() }), 0f)
    }
}
