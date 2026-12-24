package io.github.jithinspace.englishtutor.audio

import io.github.jithinspace.englishtutor.data.guide.GuideAudio
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The pill's state: [on] (off until tapped), and [speaking] while a page is being read. */
data class GuideState(
    val on: Boolean = false,
    val speaking: Boolean = false,
)

/**
 * The spoken guide on the onboarding pages (join-flow spec 11, #279). Off until the learner taps the pill; then a page
 * is read when it opens, until onboarding ends ([finish]). Tapping while it speaks stops it without reading again;
 * leaving a page, Back and Skip stop it ([stop]). If the audio cannot be had, the pill goes back to Off.
 */
@Singleton
class GuideVoice(
    private val audio: GuideAudio,
    private val player: Player,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(
        audio: GuideAudio,
        player: Player,
    ) : this(audio, player, CoroutineScope(SupervisorJob() + Dispatchers.Main))

    private val _state = MutableStateFlow(GuideState())
    val state: StateFlow<GuideState> = _state.asStateFlow()
    private var job: Job? = null
    private var turn = 0

    /** A page opened (or its error appeared): the previous voice stops and, when On, this clip is read. */
    fun pageOpened(
        clip: GuideClip,
        autoRead: Boolean = true,
    ) {
        stop()
        if (_state.value.on && autoRead) speak(clip)
    }

    /** The pill was tapped: Off turns On and reads this page; speaking stops (stays On); On turns Off. */
    fun toggle(clip: GuideClip) {
        val now = _state.value
        when {
            now.speaking -> stop()
            now.on -> _state.update { it.copy(on = false) }
            else -> {
                _state.update { it.copy(on = true) }
                speak(clip)
            }
        }
    }

    /** Stops the voice at once and keeps On or Off as it is. */
    fun stop() {
        turn++
        job?.cancel()
        job = null
        _state.update { it.copy(speaking = false) }
    }

    /** Onboarding is over: the voice stops and the pill is Off again for the next time. */
    fun finish() {
        stop()
        _state.value = GuideState()
    }

    private fun speak(clip: GuideClip) {
        val mine = ++turn
        job =
            scope.launch {
                _state.update { it.copy(speaking = true) }
                val sound = audio.load(clip)
                if (sound == null) {
                    // No voice (no connection, voice down): the pill shows Off and nothing speaks.
                    if (turn == mine) _state.value = GuideState()
                    return@launch
                }
                try {
                    player.play(sound)
                } finally {
                    // A newer page may have started meanwhile: only the voice that is current ends the speaking.
                    if (turn == mine) _state.update { it.copy(speaking = false) }
                }
            }
    }
}
