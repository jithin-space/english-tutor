package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.data.settings.LilySpeaks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The speaker on Home, Summary, Progress and Settings. [enabled] is the one switch; [speaking] while a line plays. */
data class PageVoiceState(
    val enabled: Boolean = true,
    val speaking: Boolean = false,
    /** The line being spoken, for the word highlight; null otherwise. */
    val line: SpokenLine? = null,
    /** Which of a page's several lines is being spoken (the Summary has two); null for a one-line page. */
    val index: Int? = null,
    /** The first time she speaks: a small "Tap to mute" bubble by the speaker, for [HINT_MILLIS]. */
    val showMuteHint: Boolean = false,
)

/**
 * Lily's voice outside a session (#300). One sentence per page, spoken once when the page opens (again after
 * [AGAIN_AFTER_MILLIS] away, or when the words change: a new suggestion), and stopped by any touch, scroll or leaving.
 * It follows the one "Lily speaks" setting, which is on by default. No voice (no connection, 503, daily limit) or
 * [Politeness] means silence; the page still works. Onboarding keeps its own [GuideVoice].
 */
@Singleton
class PageVoice(
    private val audio: PageAudio,
    private val player: Player,
    private val speaks: LilySpeaks,
    private val politeness: Politeness,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    @Inject
    constructor(
        audio: PageAudio,
        player: Player,
        speaks: LilySpeaks,
        politeness: Politeness,
    ) : this(
        audio,
        player,
        speaks,
        politeness,
        CoroutineScope(SupervisorJob() + Dispatchers.Main),
        System::currentTimeMillis,
    )

    private val _state = MutableStateFlow(PageVoiceState())
    val state: StateFlow<PageVoiceState> = _state.asStateFlow()
    private var job: Job? = null
    private var turn = 0
    private val spoken = HashMap<String, Pair<String, Long>>()
    private var hintStarted = false

    init {
        speaks.enabled.onEach { on -> _state.update { it.copy(enabled = on) } }.launchIn(scope)
    }

    /** A page opened with its one line: speaks it when the voice is on, allowed, and not heard just now. */
    fun pageOpened(
        page: String,
        text: String,
    ) {
        stop()
        val before = spoken[page]
        val heardJustNow = before != null && before.first == text && now() - before.second < AGAIN_AFTER_MILLIS
        if (!_state.value.enabled || heardJustNow || politeness.mustStaySilent()) return
        speak(page, text)
    }

    /**
     * A page with several lines in order (the Summary, #299): each is loaded and played after the one before. The
     * [PageVoiceState.index] says which one is playing. Heard once, like [pageOpened], and the same rules of silence.
     */
    fun linesOpened(
        page: String,
        texts: List<String>,
    ) {
        stop()
        val key = texts.joinToString("\n")
        val before = spoken[page]
        val heardJustNow = before != null && before.first == key && now() - before.second < AGAIN_AFTER_MILLIS
        if (texts.isEmpty() || heardJustNow || !canSpeak()) return
        val mine = ++turn
        job =
            scope.launch {
                try {
                    for ((index, text) in texts.withIndex()) {
                        val line = audio.load(text) ?: return@launch
                        if (turn != mine) return@launch
                        spoken[page] = key to now()
                        _state.update { it.copy(speaking = true, line = line, index = index) }
                        muteHintOnce()
                        player.play(line.audio)
                        if (turn != mine) return@launch
                    }
                } finally {
                    if (turn == mine) _state.update { it.copy(speaking = false, line = null, index = null) }
                }
            }
    }

    /** The very first time she speaks, once in the life of the app, the speaker says what a tap does. */
    private fun muteHintOnce() {
        if (hintStarted) return
        hintStarted = true
        scope.launch {
            if (speaks.muteHintShown()) return@launch
            speaks.markMuteHintShown()
            _state.update { it.copy(showMuteHint = true) }
            delay(HINT_MILLIS)
            _state.update { it.copy(showMuteHint = false) }
        }
    }

    private fun canSpeak() = _state.value.enabled && !politeness.mustStaySilent()

    /** The speaker was tapped: while it speaks it stops; On mutes everywhere (remembered); Off turns on and reads. */
    fun toggle(
        page: String,
        text: String,
    ) {
        val current = _state.value
        _state.update { it.copy(showMuteHint = false) }
        when {
            current.speaking -> stop()
            current.enabled -> scope.launch { speaks.setEnabled(false) }
            else -> {
                scope.launch { speaks.setEnabled(true) }
                _state.update { it.copy(enabled = true) }
                speak(page, text)
            }
        }
    }

    /** Any touch, scroll or leaving the page: she stops at once. */
    fun stop() {
        turn++
        job?.cancel()
        job = null
        _state.update { it.copy(speaking = false, line = null, index = null) }
    }

    private fun speak(
        page: String,
        text: String,
    ) {
        val mine = ++turn
        job =
            scope.launch {
                val line = audio.load(text) ?: return@launch
                if (turn != mine) return@launch
                spoken[page] = text to now()
                _state.update { it.copy(speaking = true, line = line) }
                muteHintOnce()
                try {
                    player.play(line.audio)
                } finally {
                    if (turn == mine) _state.update { it.copy(speaking = false, line = null) }
                }
            }
    }

    companion object {
        /** A page read once is read again only after this long away: four hours. */
        const val AGAIN_AFTER_MILLIS = 4L * 60 * 60 * 1000

        /** The "Tap to mute" bubble stays this long. */
        const val HINT_MILLIS = 5_000L
    }
}
