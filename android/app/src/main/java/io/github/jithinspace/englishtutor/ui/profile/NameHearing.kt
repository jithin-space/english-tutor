package io.github.jithinspace.englishtutor.ui.profile

import io.github.jithinspace.englishtutor.data.profile.NameHeard
import io.github.jithinspace.englishtutor.data.profile.NameVoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the "Hear it" button and the line under the field show. */
enum class HearState {
    Idle,

    /** The name is being fetched and said: the button waits. */
    Working,
    NotSpeakable,
    LimitReached,
    Offline,
    Failed,
}

/**
 * "Hear it" for the name field, shared by the welcome flow and Profile: one press at a time, the problem of the last
 * press shown until the learner changes the text ([reset]) or presses again.
 */
class NameHearing(
    private val voice: NameVoice,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(HearState.Idle)
    val state: StateFlow<HearState> = _state.asStateFlow()

    fun hear(sound: String) {
        if (_state.value == HearState.Working || sound.isBlank()) return
        _state.value = HearState.Working
        scope.launch {
            _state.value =
                when (voice.hear(sound.trim())) {
                    NameHeard.Played -> HearState.Idle
                    NameHeard.NotSpeakable -> HearState.NotSpeakable
                    NameHeard.LimitReached -> HearState.LimitReached
                    NameHeard.Offline -> HearState.Offline
                    NameHeard.Failed -> HearState.Failed
                }
        }
    }

    /** The text changed: an old problem no longer applies. A sound still playing is left to finish. */
    fun reset() {
        if (_state.value != HearState.Working) _state.value = HearState.Idle
    }
}
