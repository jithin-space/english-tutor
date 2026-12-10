package io.github.jithinspace.englishtutor.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class Recording(
    val file: File,
    val durationMillis: Long,
)

interface Recorder {
    /** Starts recording. Returns false if the microphone could not be opened. */
    fun start(): Boolean

    /** Stops recording and returns the finished WAV file, or null if nothing was recording. */
    suspend fun stop(): Recording?

    /** Stops recording and deletes the file. */
    fun cancel()
}

/**
 * Records 16 kHz mono 16-bit PCM with AudioRecord into a WAV file in the cache directory.
 * Uses the VOICE_RECOGNITION source, which skips most of the device's audio processing, so the
 * server gets a clean signal for transcription and, later, pronunciation analysis.
 */
@Singleton
class AudioRecordRecorder
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : Recorder {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var active: Deferred<Recording?>? = null

        @Volatile private var recording = false

        override fun start(): Boolean {
            if (active != null) return false
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            if (permission != PackageManager.PERMISSION_GRANTED) return false
            val record = openAudioRecord() ?: return false
            val file = File(context.cacheDir, "turn-${System.currentTimeMillis()}.wav")
            recording = true
            active = scope.async { capture(record, file) }
            return true
        }

        override suspend fun stop(): Recording? {
            val finishing = active ?: return null
            recording = false
            active = null
            return finishing.await()
        }

        override fun cancel() {
            val finishing = active ?: return
            recording = false
            active = null
            scope.launch { finishing.await()?.file?.delete() }
        }

        /** Runs on the IO dispatcher until [recording] is false. Returns null if anything failed. */
        private fun capture(
            record: AudioRecord,
            file: File,
        ): Recording? {
            val buffer = ByteArray(BUFFER_BYTES)
            return try {
                WavWriter(file)
                    .use { writer ->
                        record.startRecording()
                        copyUntilReleased(record, writer, buffer)
                        writer
                    }.let { writer -> Recording(file, writer.durationMillis) }
            } catch (_: IOException) {
                file.delete() // for example, storage is full
                null
            } catch (_: IllegalStateException) {
                file.delete() // the recorder could not start
                null
            } finally {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
                record.release()
            }
        }

        private fun copyUntilReleased(
            record: AudioRecord,
            writer: WavWriter,
            buffer: ByteArray,
        ) {
            while (recording) {
                val read = record.read(buffer, 0, buffer.size)
                // Negative codes (for example ERROR_DEAD_OBJECT when a call takes the mic) end the turn.
                if (read < 0) return
                writer.write(buffer, 0, read)
            }
        }

        private fun openAudioRecord(): AudioRecord? {
            val minBuffer =
                AudioRecord.getMinBufferSize(WavWriter.SAMPLE_RATE, CHANNEL, ENCODING)
            if (minBuffer <= 0) return null
            return try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    WavWriter.SAMPLE_RATE,
                    CHANNEL,
                    ENCODING,
                    maxOf(minBuffer, BUFFER_BYTES) * 2,
                ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private companion object {
            const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
            const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
            const val BUFFER_BYTES = 3200 // 100 ms of 16 kHz 16-bit mono
        }
    }
