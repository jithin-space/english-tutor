package io.github.jithinspace.englishtutor.ui.components

import io.github.jithinspace.englishtutor.audio.loudness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LilyMouthTest {
    @Test
    fun `loudness picks closed, half or open`() {
        assertEquals(LilyMouth.Closed, mouthFor(0.05f))
        assertEquals(LilyMouth.Half, mouthFor(0.1f))
        assertEquals(LilyMouth.Ah, mouthFor(0.3f))
        assertEquals(LilyMouth.Ah, mouthFor(0.9f))
    }

    @Test
    fun `the shape changes at most every 80 ms`() {
        val tracker = MouthTracker()
        assertEquals(LilyMouth.Closed, tracker.update(0, 0f))
        assertEquals(LilyMouth.Ah, tracker.update(100, 0.9f))
        assertEquals(LilyMouth.Ah, tracker.update(130, 0f))
        assertEquals(LilyMouth.Closed, tracker.update(190, 0f))
    }

    @Test
    fun `oo shows about every 1_2 s of speech`() {
        val tracker = MouthTracker()
        val seen = mutableSetOf<LilyMouth>()
        var now = 0L
        while (now < 1_500) {
            seen += tracker.update(now, 0.9f)
            now += 33
        }
        assertTrue(LilyMouth.Oo in seen)
    }

    @Test
    fun `a smile shows when a long stretch of speech ends`() {
        val tracker = MouthTracker()
        var now = 0L
        while (now < 1_100) {
            tracker.update(now, 0.9f)
            now += 33
        }
        val seen = mutableSetOf<LilyMouth>()
        repeat(10) {
            seen += tracker.update(now, 0f)
            now += 33
        }
        assertTrue(LilyMouth.Ee in seen)
    }

    @Test
    fun `a short sound does not smile`() {
        val tracker = MouthTracker()
        tracker.update(0, 0.9f)
        tracker.update(300, 0.9f)
        assertEquals(LilyMouth.Ah, tracker.update(350, 0f))
        assertEquals(LilyMouth.Closed, tracker.update(600, 0f))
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
