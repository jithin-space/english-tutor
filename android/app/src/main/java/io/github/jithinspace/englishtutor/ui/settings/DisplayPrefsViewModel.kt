package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.data.settings.TalkModePreference
import io.github.jithinspace.englishtutor.data.settings.ThemeChoice
import io.github.jithinspace.englishtutor.data.settings.ThemePreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The theme and talk button choices: read by the activity and the practice screen, changed in Settings. */
@HiltViewModel
class DisplayPrefsViewModel
    @Inject
    constructor(
        private val themePreference: ThemePreference,
        private val talkModePreference: TalkModePreference,
    ) : ViewModel() {
        val theme: StateFlow<ThemeChoice> =
            themePreference.choice.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeChoice.System)
        val talkMode: StateFlow<TalkMode> =
            talkModePreference.mode.stateIn(viewModelScope, SharingStarted.Eagerly, TalkMode.Both)

        fun setTheme(choice: ThemeChoice) {
            viewModelScope.launch { themePreference.set(choice) }
        }

        fun setTalkMode(mode: TalkMode) {
            viewModelScope.launch { talkModePreference.set(mode) }
        }
    }
