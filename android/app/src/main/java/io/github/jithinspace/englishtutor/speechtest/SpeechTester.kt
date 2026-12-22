package io.github.jithinspace.englishtutor.speechtest

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** One finished try, for the list on the screen. */
data class TestRun(
    val recognizer: String,
    val audioMode: String,
    val text: String,
    val millis: Long?,
)

/**
 * Throwaway speech test: hold to talk, feed the phone's recogniser, show the partial and final text and the time from
 * release to the final text. Nothing leaves the phone from here except what the chosen recogniser does itself.
 */
class SpeechTester(
    private val context: Context,
) {
    val options = listRecognizers(context)
    var chosen by mutableStateOf(options.first())
    val canFeedOwnAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var ownAudio by mutableStateOf(canFeedOwnAudio)
    var status by mutableStateOf("Hold the button and say a sentence.")
    var partial by mutableStateOf("")
    var finalText by mutableStateOf("")
    var millis by mutableStateOf<Long?>(null)
    var audioNote by mutableStateOf("")
    val runs = mutableStateListOf<TestRun>()

    private val wav = File(context.cacheDir, "speechtest.wav")
    private var recognizer: SpeechRecognizer? = null
    private var audio: OwnAudio? = null
    private var readEnd: ParcelFileDescriptor? = null
    private var feeding = false
    private var releasedAt = 0L

    private val listener =
        object : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle?) {
                partial = firstResult(partialResults).orEmpty()
            }

            override fun onResults(results: Bundle?) {
                millis = SystemClock.elapsedRealtime() - releasedAt
                finalText = firstResult(results).orEmpty()
                status = "Done."
                finish()
            }

            override fun onError(error: Int) {
                finalText = "(no text: ${errorName(error)})"
                status = "The recogniser reported ${errorName(error)}."
                finish()
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    fun press() {
        destroy()
        partial = ""
        finalText = ""
        millis = null
        audioNote = ""
        val created = create(chosen)
        if (created == null) {
            status = "This recogniser is not available on the phone."
            return
        }
        created.setRecognitionListener(listener)
        recognizer = created
        feeding = ownAudio && canFeedOwnAudio
        val intent = baseIntent()
        if (feeding) feed(intent)
        status = "Listening… release when you finish."
        created.startListening(intent)
    }

    fun release() {
        releasedAt = SystemClock.elapsedRealtime()
        if (audio != null) audio?.stop() else recognizer?.stopListening()
        status = "Waiting for the final text…"
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
        audio?.stop()
        audio = null
        readEnd?.close()
        readEnd = null
    }

    private fun feed(intent: Intent) {
        val pipe = ParcelFileDescriptor.createPipe()
        readEnd = pipe[0]
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
        audio = OwnAudio(wav, pipe[1]).also { it.start() }
    }

    private fun finish() {
        val seconds = audio?.durationMillis?.let { it / MILLIS_PER_SECOND.toDouble() }
        audioNote =
            if (seconds != null) {
                "Our own recording: %.1f s, WAV %d bytes (kept on the phone).".format(seconds, wav.length())
            } else {
                "The recogniser used the microphone itself, so we made no recording."
            }
        runs.add(
            0,
            TestRun(
                chosen.label,
                if (feeding) "our audio fed in" else "recogniser's own mic",
                finalText,
                millis,
            ),
        )
    }

    private fun create(option: RecognizerOption): SpeechRecognizer? =
        when {
            option.onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            option.component != null -> SpeechRecognizer.createSpeechRecognizer(context, option.component)
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            else -> null
        }

    private fun baseIntent() =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

    private fun firstResult(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun errorName(code: Int): String =
        when (code) {
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network timeout"
            SpeechRecognizer.ERROR_NETWORK -> "network error"
            SpeechRecognizer.ERROR_AUDIO -> "audio error"
            SpeechRecognizer.ERROR_SERVER -> "server error"
            SpeechRecognizer.ERROR_CLIENT -> "client error"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no speech heard"
            SpeechRecognizer.ERROR_NO_MATCH -> "no match"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "recogniser busy"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "missing permission"
            else -> "error $code"
        }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val MILLIS_PER_SECOND = 1_000
    }
}
