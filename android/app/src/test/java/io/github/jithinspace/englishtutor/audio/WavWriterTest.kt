package io.github.jithinspace.englishtutor.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavWriterTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `writes a 16 kHz mono 16-bit PCM header with the right sizes`() {
        val file = folder.newFile("turn.wav")
        val pcm = ByteArray(32_000) { (it % 256).toByte() } // one second

        val writer = WavWriter(file)
        writer.write(pcm, 0, 16_000)
        writer.write(pcm, 16_000, 16_000)
        assertEquals(1_000L, writer.durationMillis)
        writer.close()

        val bytes = file.readBytes()
        val header = ByteBuffer.wrap(bytes, 0, WavWriter.HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(WavWriter.HEADER_BYTES + pcm.size, bytes.size)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals(36 + pcm.size, header.getInt(4))
        assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(bytes, 12, 4, Charsets.US_ASCII))
        assertEquals(1, header.getShort(20).toInt()) // PCM
        assertEquals(1, header.getShort(22).toInt()) // mono
        assertEquals(16_000, header.getInt(24))
        assertEquals(32_000, header.getInt(28)) // byte rate
        assertEquals(2, header.getShort(32).toInt()) // block align
        assertEquals(16, header.getShort(34).toInt()) // bits per sample
        assertEquals("data", String(bytes, 36, 4, Charsets.US_ASCII))
        assertEquals(pcm.size, header.getInt(40))
        assertArrayEquals(pcm, bytes.copyOfRange(WavWriter.HEADER_BYTES, bytes.size))
    }

    @Test
    fun `an empty recording is still a valid WAV file`() {
        val file = folder.newFile("empty.wav")
        WavWriter(file).close()

        val bytes = file.readBytes()
        assertEquals(WavWriter.HEADER_BYTES, bytes.size)
        assertEquals(0, ByteBuffer.wrap(bytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int)
    }
}
