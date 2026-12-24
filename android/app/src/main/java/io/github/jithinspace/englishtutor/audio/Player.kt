package io.github.jithinspace.englishtutor.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jithinspace.englishtutor.data.ReplyAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume

interface Player {
    /** Loudness of the sound being played, 0 to 1, for Lily's mouth. 0 when nothing plays or it cannot be read. */
    val level: StateFlow<Float> get() = MutableStateFlow(0f)

    /** Where the sound being played is, in ms from its start, for the word that is tinted. 0 when nothing plays. */
    val position: StateFlow<Int> get() = MutableStateFlow(0)

    /**
     * Plays the audio and returns when it finishes. Cancelling the coroutine stops playback.
     * [onStarted] is called once, right when the player starts, which is the first sound the learner can hear.
     */
    suspend fun play(
        audio: ReplyAudio,
        onStarted: () -> Unit = {},
    )
}

class MediaPlayerPlayer
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : Player {
        private val _level = MutableStateFlow(0f)
        override val level: StateFlow<Float> = _level.asStateFlow()
        private val _position = MutableStateFlow(0)
        override val position: StateFlow<Int> = _position.asStateFlow()

        override suspend fun play(
            audio: ReplyAudio,
            onStarted: () -> Unit,
        ) {
            val file = File(context.cacheDir, "reply.${audio.format}")
            withContext(Dispatchers.IO) { file.writeBytes(audio.bytes) }
            val player = MediaPlayer()
            var visualizer: Visualizer? = null
            try {
                player.setDataSource(file.path)
                withContext(Dispatchers.IO) { player.prepare() }
                coroutineScope {
                    val ticker = launch { followPosition(player) }
                    try {
                        suspendCancellableCoroutine { continuation ->
                            player.setOnCompletionListener { continuation.resume(Unit) }
                            player.setOnErrorListener { _, _, _ ->
                                continuation.resume(Unit)
                                true
                            }
                            player.start()
                            visualizer = watchLevel(player)
                            onStarted()
                        }
                    } finally {
                        ticker.cancel()
                    }
                }
            } catch (_: IOException) {
                // A reply that cannot be played still shows as text.
            } finally {
                visualizer?.release()
                _level.value = 0f
                _position.value = 0
                player.release()
            }
        }

        /** Reports where [player] is every [POSITION_MILLIS] while it plays, for the word-by-word tint. */
        private suspend fun followPosition(player: MediaPlayer) {
            while (true) {
                // A player that just went to its error state throws here: keep the last position.
                runCatching { player.currentPosition }.onSuccess { _position.value = it }
                delay(POSITION_MILLIS)
            }
        }

        /** Reads the loudness of [player] for the face. Needs the microphone permission, else the level stays 0. */
        private fun watchLevel(player: MediaPlayer): Visualizer? =
            try {
                Visualizer(player.audioSessionId).also { visualizer ->
                    visualizer.captureSize = Visualizer.getCaptureSizeRange()[0]
                    visualizer.setDataCaptureListener(
                        object : Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(
                                v: Visualizer?,
                                waveform: ByteArray?,
                                samplingRate: Int,
                            ) {
                                waveform?.let { _level.value = loudness(it) }
                            }

                            override fun onFftDataCapture(
                                v: Visualizer?,
                                fft: ByteArray?,
                                samplingRate: Int,
                            ) = Unit
                        },
                        Visualizer.getMaxCaptureRate() / 2,
                        true,
                        false,
                    )
                    visualizer.enabled = true
                }
            } catch (_: RuntimeException) {
                null
            }
    }

/** Loudness 0 to 1 of an unsigned 8-bit waveform (silence is 128), as the root mean square, boosted for speech. */
internal fun loudness(waveform: ByteArray): Float {
    if (waveform.isEmpty()) return 0f
    var sum = 0.0
    for (b in waveform) {
        val centred = (b.toInt() and BYTE_MASK) - SILENCE
        sum += centred * centred
    }
    val rms = kotlin.math.sqrt(sum / waveform.size) / SILENCE
    return (rms * SPEECH_GAIN).toFloat().coerceIn(0f, 1f)
}

private const val POSITION_MILLIS = 40L
private const val SPEECH_GAIN = 4.0
private const val SILENCE = 128
private const val BYTE_MASK = 0xFF
