package io.github.jithinspace.englishtutor.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import javax.inject.Inject

/**
 * Encodes the 16 kHz mono WAV recording as AAC-LC at 32 kbit/s in an MP4 (m4a) file, about 8 times smaller.
 * The server accepts it (audio/mp4). Ogg/Opus would be smaller still, but MediaMuxer can only write Ogg from
 * Android 10 and minSdk here is 26. Any failure returns null, and the app then uploads the WAV as before.
 */
class AacCompressor
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : AudioCompressor {
        override suspend fun compress(wav: File): CompressedAudio? =
            withContext(Dispatchers.IO) {
                val out = File(context.cacheDir, wav.nameWithoutExtension + ".m4a")
                val checkActive = { ensureActive() }
                try {
                    AacEncoding(wav, out, checkActive).run()
                    // An empty or missing file would be answered with a 422; the WAV is the better upload.
                    if (out.length() > 0) CompressedAudio(out, MEDIA_TYPE) else null.also { out.delete() }
                } catch (e: CancellationException) {
                    // A CancellationException is an IllegalStateException: pass it on, do not turn it into a fallback.
                    out.delete()
                    throw e
                } catch (_: IOException) {
                    out.delete()
                    null
                } catch (_: IllegalStateException) {
                    out.delete()
                    null
                } catch (_: IllegalArgumentException) {
                    out.delete()
                    null
                }
            }

        private companion object {
            const val MEDIA_TYPE = "audio/mp4"
        }
    }

/**
 * One encoding run: PCM from the WAV goes into the AAC codec, and its output into the MP4 muxer.
 * [checkActive] throws when the caller was cancelled. A stalled codec ends in an [IllegalStateException]
 * after a deadline, so the caller falls back to the WAV.
 */
private class AacEncoding(
    private val wav: File,
    private val out: File,
    private val checkActive: () -> Unit,
) {
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var muxerStarted = false
    private var endReached = false
    private var inputDone = false
    private var outputDone = false
    private var presentationUs = 0L

    // A chunk read from the file but not yet queued: it is kept until an input buffer is free, never dropped.
    private val chunk = ByteArray(CHUNK_BYTES)
    private var chunkSize = 0

    fun run() {
        try {
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec = encoder
            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            encoder.configure(audioFormat(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            wav.inputStream().buffered().use { encode(encoder, it) }
            check(muxerStarted) { "The encoder produced no output" }
        } finally {
            release()
        }
    }

    private fun encode(
        encoder: MediaCodec,
        input: InputStream,
    ) {
        input.skip(WavWriter.HEADER_BYTES.toLong())
        val deadline = System.nanoTime() + deadlineNanos()
        while (!outputDone) {
            checkActive()
            check(System.nanoTime() < deadline) { "AAC encoding took too long" }
            if (!inputDone) feed(encoder, input)
            drain(encoder)
        }
    }

    /** At least 10 s, or 5 times the length of the recording for a long one. */
    private fun deadlineNanos(): Long {
        val recordingMillis = wav.length() / BYTES_PER_MILLI
        return maxOf(MIN_DEADLINE_MILLIS, recordingMillis * DEADLINE_FACTOR) * NANOS_PER_MILLI
    }

    private fun audioFormat() =
        MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_BYTES)
        }

    /** Reads from the file only when the previous chunk has been queued, and queues only into a free buffer. */
    private fun feed(
        encoder: MediaCodec,
        input: InputStream,
    ) {
        if (chunkSize == 0 && !endReached) {
            chunkSize = input.read(chunk)
            if (chunkSize <= 0) {
                chunkSize = 0
                endReached = true
            }
        }
        val index = encoder.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return
        val buffer = encoder.getInputBuffer(index) ?: return
        buffer.clear()
        if (endReached) {
            encoder.queueInputBuffer(index, 0, 0, presentationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
        } else {
            val size = minOf(chunkSize, buffer.capacity())
            buffer.put(chunk, 0, size)
            encoder.queueInputBuffer(index, 0, size, presentationUs, 0)
            presentationUs += (size / BYTES_PER_SAMPLE) * MICROS_PER_SECOND / SAMPLE_RATE
            chunkSize = 0
        }
    }

    private fun drain(encoder: MediaCodec) {
        val index = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
        when {
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                val output = checkNotNull(muxer)
                track = output.addTrack(encoder.outputFormat)
                output.start()
                muxerStarted = true
            }
            index >= 0 -> {
                encoder.getOutputBuffer(index)?.let(::write)
                encoder.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }
    }

    private fun write(buffer: ByteBuffer) {
        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        if (isConfig || info.size <= 0 || !muxerStarted) return
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        muxer?.writeSampleData(track, buffer, info)
    }

    private fun release() {
        codec?.let {
            runCatching { it.stop() }
            it.release()
        }
        muxer?.let {
            if (muxerStarted) runCatching { it.stop() }
            it.release()
        }
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val BIT_RATE = 32_000
        const val CHUNK_BYTES = 4_096
        const val BYTES_PER_SAMPLE = 2
        const val BYTES_PER_MILLI = 32L
        const val MICROS_PER_SECOND = 1_000_000L
        const val NANOS_PER_MILLI = 1_000_000L
        const val TIMEOUT_US = 10_000L
        const val MIN_DEADLINE_MILLIS = 10_000L
        const val DEADLINE_FACTOR = 5L
    }
}
