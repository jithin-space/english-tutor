package io.github.jithinspace.englishtutor.audio

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Writes 16-bit PCM samples to a WAV file. The header is written with placeholder sizes
 * and fixed when the writer is closed.
 */
class WavWriter(
    file: File,
    private val sampleRate: Int = SAMPLE_RATE,
    private val channels: Int = 1,
) : Closeable {
    private val out = RandomAccessFile(file, "rw")
    private var dataBytes = 0L

    init {
        out.setLength(0)
        out.write(header(0))
    }

    /** Appends little-endian 16-bit PCM bytes, as read from AudioRecord. */
    fun write(
        pcm: ByteArray,
        offset: Int = 0,
        length: Int = pcm.size,
    ) {
        out.write(pcm, offset, length)
        dataBytes += length
    }

    val durationMillis: Long
        get() = dataBytes * MILLIS_PER_SECOND / (sampleRate.toLong() * channels * BYTES_PER_SAMPLE)

    override fun close() {
        out.seek(0)
        out.write(header(dataBytes))
        out.close()
    }

    private fun header(dataSize: Long): ByteArray {
        val byteRate = sampleRate * channels * BYTES_PER_SAMPLE
        return ByteBuffer
            .allocate(HEADER_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray(Charsets.US_ASCII))
            .putInt((RIFF_OVERHEAD + dataSize).toInt())
            .put("WAVE".toByteArray(Charsets.US_ASCII))
            .put("fmt ".toByteArray(Charsets.US_ASCII))
            .putInt(FMT_CHUNK_SIZE)
            .putShort(PCM_FORMAT)
            .putShort(channels.toShort())
            .putInt(sampleRate)
            .putInt(byteRate)
            .putShort((channels * BYTES_PER_SAMPLE).toShort())
            .putShort(BITS_PER_SAMPLE)
            .put("data".toByteArray(Charsets.US_ASCII))
            .putInt(dataSize.toInt())
            .array()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val HEADER_BYTES = 44
        private const val RIFF_OVERHEAD = 36L
        private const val FMT_CHUNK_SIZE = 16
        private const val PCM_FORMAT: Short = 1
        private const val BITS_PER_SAMPLE: Short = 16
        private const val BYTES_PER_SAMPLE = 2
        private const val MILLIS_PER_SECOND = 1000L
    }
}
