package io.github.jithinspace.englishtutor.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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
                try {
                    AacEncoding(wav, out).run()
                    CompressedAudio(out, MEDIA_TYPE)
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

/** One encoding run: PCM from the WAV goes into the AAC codec, and its output into the MP4 muxer. */
private class AacEncoding(
    private val wav: File,
    private val out: File,
) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var muxerStarted = false
    private var inputDone = false
    private var outputDone = false
    private var presentationUs = 0L

    fun run() {
        try {
            codec.configure(audioFormat(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            wav.inputStream().buffered().use(::encode)
        } finally {
            release()
        }
    }

    private fun encode(input: InputStream) {
        input.skip(WavWriter.HEADER_BYTES.toLong())
        val chunk = ByteArray(CHUNK_BYTES)
        while (!outputDone) {
            if (!inputDone) feed(input.read(chunk), chunk)
            drain()
        }
    }

    private fun audioFormat() =
        MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_BYTES)
        }

    private fun feed(
        read: Int,
        chunk: ByteArray,
    ) {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index) ?: return
        buffer.clear()
        if (read <= 0) {
            codec.queueInputBuffer(index, 0, 0, presentationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
        } else {
            val size = minOf(read, buffer.capacity())
            buffer.put(chunk, 0, size)
            codec.queueInputBuffer(index, 0, size, presentationUs, 0)
            presentationUs += (size / BYTES_PER_SAMPLE) * MICROS_PER_SECOND / SAMPLE_RATE
        }
    }

    private fun drain() {
        val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
        when {
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                muxerStarted = true
            }
            index >= 0 -> {
                codec.getOutputBuffer(index)?.let(::write)
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            }
        }
    }

    private fun write(buffer: ByteBuffer) {
        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        if (isConfig || info.size <= 0 || !muxerStarted) return
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        muxer.writeSampleData(track, buffer, info)
    }

    private fun release() {
        runCatching { codec.stop() }
        codec.release()
        if (muxerStarted) runCatching { muxer.stop() }
        muxer.release()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val BIT_RATE = 32_000
        const val CHUNK_BYTES = 4_096
        const val BYTES_PER_SAMPLE = 2
        const val MICROS_PER_SECOND = 1_000_000L
        const val TIMEOUT_US = 10_000L
    }
}
