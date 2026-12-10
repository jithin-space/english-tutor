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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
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
        private var job: Job? = null
        private var current: Active? = null

        @Volatile private var recording = false

        private class Active(
            val file: File,
            val writer: WavWriter,
        )

        override fun start(): Boolean {
            if (job != null) return false
            val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            if (permission != PackageManager.PERMISSION_GRANTED) return false
            val record = openAudioRecord() ?: return false
            val file = File(context.cacheDir, "turn-${System.currentTimeMillis()}.wav")
            val active = Active(file, WavWriter(file))
            current = active
            recording = true
            job =
                scope.launch {
                    val buffer = ByteArray(BUFFER_BYTES)
                    try {
                        record.startRecording()
                        while (recording) {
                            val read = record.read(buffer, 0, buffer.size)
                            if (read > 0) active.writer.write(buffer, 0, read)
                        }
                    } catch (_: IllegalStateException) {
                        // The microphone was taken away (for example by a phone call); keep what we have.
                    } finally {
                        if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
                        record.release()
                    }
                }
            return true
        }

        override suspend fun stop(): Recording? {
            val active = current ?: return null
            recording = false
            job?.join()
            job = null
            current = null
            active.writer.close()
            return Recording(active.file, active.writer.durationMillis)
        }

        override fun cancel() {
            val active = current ?: return
            val finishing = job
            recording = false
            job = null
            current = null
            scope.launch {
                finishing?.join()
                active.writer.close()
                active.file.delete()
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
