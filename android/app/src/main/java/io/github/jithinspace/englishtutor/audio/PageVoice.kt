package io.github.jithinspace.englishtutor.audio

import android.util.Log
import io.github.jithinspace.englishtutor.data.guide.PageAudio
import io.github.jithinspace.englishtutor.data.guide.SpokenLine
import io.github.jithinspace.englishtutor.data.settings.LilySpeaks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
)

/**
 * The tutor's voice outside a session (#300). A page reads what it shows, line by line, once when it opens (again after
 * [AGAIN_AFTER_MILLIS] away, or when the words change). Only the Sound button, leaving the page or starting a practice
 * stops it (a touch or a scroll does not); every stop is logged with its reason. A line that cannot be loaded is
 * tried once more, then skipped: the next line still plays.
 * It follows the one "speaks" setting, on by default; the Sound button always switches it. No voice (no connection,
 * 503, daily limit) or [Politeness] means silence, and the page still works. Onboarding keeps its own [GuideVoice].
 */
@Suppress("LongParameterList")
@Singleton
class PageVoice(
    private val audio: PageAudio,
    private val player: Player,
    private val speaks: LilySpeaks,
    private val politeness: Politeness,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val onStop: (String) -> Unit = {},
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
        { reason -> Log.d(TAG, "stopped: $reason") },
    )

    private val _state = MutableStateFlow(PageVoiceState())
    val state: StateFlow<PageVoiceState> = _state.asStateFlow()
    private var job: Job? = null
    private var turn = 0
    private val spoken = HashMap<String, Pair<String, Long>>()
    private var reading: String? = null

    // Lines being loaded or already loaded, by text: every line of a page is asked for at once, so the next one is
    // ready when the one before it ends (no gap between sentences), and a page can be made ready before it opens.
    private val loading = HashMap<String, Deferred<SpokenLine?>>()

    // What the last tap on the button asked for, until the saved setting catches up with it: with two quick taps the
    // first write can arrive after the second tap, and must not undo it.
    private var asked: Boolean? = null

    init {
        speaks.enabled
            .onEach { on -> settingChanged(on) }
            .launchIn(scope)
    }

    /** A page opened with its one line: speaks it when the voice is on, allowed, and not heard just now. */
    fun pageOpened(
        page: String,
        text: String,
    ) = linesOpened(page, listOf(text))

    /**
     * A page with several lines in order (the Summary): each is loaded and played after the one before. The
     * [PageVoiceState.index] says which one is playing. Heard once and the same rules of silence as any page.
     */
    fun linesOpened(
        page: String,
        texts: List<String>,
    ) {
        stop("page opened")
        val key = texts.joinToString("\n")
        val before = spoken[page]
        val heardJustNow = before != null && before.first == key && now() - before.second < AGAIN_AFTER_MILLIS
        if (texts.isEmpty() || heardJustNow || !canSpeak()) {
            // Lines made ready for a page that is not read now are not kept.
            texts.forEach { loading.remove(it)?.cancel() }
            return
        }
        read(page, texts)
    }

    private fun loadAsync(text: String): Deferred<SpokenLine?> =
        loading.getOrPut(text) {
            // A line that fails is tried once more, then skipped.
            scope.async { audio.load(text) ?: audio.load(text) }
        }

    /**
     * The Summary is about to open: asks for all its lines now and waits until the first is ready, but never longer
     * than [timeoutMillis]. With the voice off, or a phone that must stay silent, it returns at once. The lines are
     * then read by [linesOpened] without waiting again.
     */
    suspend fun makeReady(
        texts: List<String>,
        timeoutMillis: Long,
    ) {
        if (texts.isEmpty() || !canSpeak()) return
        texts.forEach(::loadAsync)
        withTimeoutOrNull(timeoutMillis) { loadAsync(texts.first()).await() }
    }

    private fun settingChanged(on: Boolean) {
        val wanted = asked
        if (wanted != null) {
            if (on == wanted) asked = null
            return
        }
        _state.update { it.copy(enabled = on) }
        // Turned off somewhere else (the Settings row): she stops now, not at the end of the line.
        if (!on) stop("sound turned off in Settings")
    }

    /** True when [page] is the page being read, or nothing is (a page key may carry a ":session" suffix). */
    private fun isReading(page: String): Boolean {
        val current = reading ?: return true
        return current == page || current.startsWith("$page:")
    }

    private fun canSpeak() = _state.value.enabled && !politeness.mustStaySilent()

    /**
     * The Sound button was tapped: it ALWAYS switches the setting (remembered everywhere). Turning it off silences her;
     * turning it on reads the page again, unless the phone must stay silent (the button still says on).
     */
    fun toggle(
        page: String,
        texts: List<String>,
    ) {
        if (_state.value.enabled) {
            asked = false
            _state.update { it.copy(enabled = false) }
            scope.launch { speaks.setEnabled(false) }
            stop("sound turned off")
        } else {
            asked = true
            _state.update { it.copy(enabled = true) }
            scope.launch { speaks.setEnabled(true) }
            if (texts.isNotEmpty() && !politeness.mustStaySilent()) {
                stop("sound turned on")
                read(page, texts)
            }
        }
    }

    /**
     * Leaving the page, the Sound button, another sound or a call: she stops at once. A touch or a scroll does not
     * stop her. [reason] is logged, so a stop can be explained. With
     * [onlyPage] (a page being left) she stops only if that page is the one being read: the next page may already have
     * started, and a page that is gone must not cut it off.
     */
    fun stop(
        reason: String = "unknown",
        onlyPage: String? = null,
    ) {
        if (onlyPage != null && !isReading(onlyPage)) return
        if (_state.value.speaking) onStop(reason)
        turn++
        job?.cancel()
        job = null
        _state.update { it.copy(speaking = false, line = null, index = null) }
    }

    /**
     * A play button on a correction: says [text] now, also with the sound off (the learner asked for this line), and
     * stops what is playing. Silent when the phone must stay silent or the line cannot be loaded (no connection, the
     * daily limit); the page still works. [page] is the page's key, so leaving the page stops it.
     */
    fun sayNow(
        page: String,
        text: String,
    ) {
        if (text.isBlank() || politeness.mustStaySilent()) return
        stop("play button")
        val mine = ++turn
        reading = page
        job =
            scope.launch {
                try {
                    val line = loadAsync(text).await() ?: return@launch
                    if (turn != mine) return@launch
                    _state.update { it.copy(speaking = true, line = line, index = null) }
                    player.play(line.audio)
                } finally {
                    loading.remove(text)
                    if (turn == mine) _state.update { it.copy(speaking = false, line = null, index = null) }
                }
            }
    }

    private fun read(
        page: String,
        texts: List<String>,
    ) {
        val key = texts.joinToString("\n")
        val mine = ++turn
        reading = page
        job =
            scope.launch {
                try {
                    texts.forEach(::loadAsync)
                    for ((index, text) in texts.withIndex()) {
                        // A line that failed twice is skipped: the next line still plays.
                        val line = loadAsync(text).await()
                        if (line == null) {
                            loading.remove(text)
                            continue
                        }
                        if (turn != mine) return@launch
                        spoken[page] = key to now()
                        _state.update { it.copy(speaking = true, line = line, index = index) }
                        player.play(line.audio)
                        if (turn != mine) return@launch
                    }
                } finally {
                    texts.forEach { loading.remove(it) }
                    if (turn == mine) _state.update { it.copy(speaking = false, line = null, index = null) }
                }
            }
    }

    companion object {
        /** A page read once is read again only after this long away: four hours. */
        const val AGAIN_AFTER_MILLIS = 4L * 60 * 60 * 1000

        private const val TAG = "PageVoice"
    }
}
