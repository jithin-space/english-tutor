package io.github.jithinspace.englishtutor.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessTest {
    private fun pcm(vararg samples: Int): ByteArray =
        samples.flatMap { listOf((it and 0xFF).toByte(), ((it shr 8) and 0xFF).toByte()) }.toByteArray()

    @Test
    fun `silence is zero and an empty buffer is zero`() {
        assertEquals(0f, loudness(pcm(0, 0, 0, 0), 8), 0f)
        assertEquals(0f, loudness(ByteArray(0), 0), 0f)
    }

    @Test
    fun `loud speech reaches one and is capped there`() {
        assertEquals(1f, loudness(pcm(20000, -20000, 20000, -20000), 8), 0f)
    }

    @Test
    fun `normal speech sits between silence and full scale, negative samples count`() {
        val level = loudness(pcm(3000, -3000, 3000, -3000), 8)

        assertTrue(level > 0.4f && level < 0.6f)
    }
}
