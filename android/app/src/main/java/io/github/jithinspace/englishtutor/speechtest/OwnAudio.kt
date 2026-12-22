package io.github.jithinspace.englishtutor.speechtest

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import io.github.jithinspace.englishtutor.audio.WavWriter
import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

private const val SAMPLE_RATE = 16_000
private const val CHUNK_BYTES = 3_200

/**
 * Records 16 kHz mono audio to [wav] and feeds the same samples to a recogniser through [writeEnd] of a pipe, so only
 * one reader uses the microphone. A pump thread does the pipe writes: a recogniser that ignores the audio source never
 * reads, and that must not block the recording.
 */
class OwnAudio(
    private val wav: File,
    private val writeEnd: ParcelFileDescriptor,
) {
    @Volatile private var running = false

    @Volatile var durationMillis = 0L
        private set

    private val queue = LinkedBlockingQueue<ByteArray>()

    fun start() {
        running = true
        thread(name = "speechtest-pump") { pump() }
        thread(name = "speechtest-record") { record() }
    }

    fun stop() {
        running = false
    }

    @SuppressLint("MissingPermission")
    private fun record() {
        val minimum =
            AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val source =
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minimum, CHUNK_BYTES * 2),
            )
        try {
            WavWriter(wav).use { writer ->
                source.startRecording()
                capture(source, writer)
                source.stop()
                durationMillis = writer.durationMillis
            }
        } finally {
            source.release()
            queue.put(ByteArray(0))
        }
    }

    private fun capture(
        source: AudioRecord,
        writer: WavWriter,
    ) {
        val buffer = ByteArray(CHUNK_BYTES)
        while (running) {
            val read = source.read(buffer, 0, buffer.size)
            if (read > 0) {
                writer.write(buffer, 0, read)
                queue.put(buffer.copyOf(read))
            }
        }
    }

    private fun pump() {
        ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
            try {
                var chunk = queue.take()
                while (chunk.isNotEmpty()) {
                    out.write(chunk)
                    chunk = queue.take()
                }
            } catch (_: IOException) {
                // The recogniser closed its end: nothing more to feed.
            }
        }
    }
}
