package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.LilySpeaks
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "Lily speaks" switch (#300): on by default, remembered once muted. */
@HiltViewModel
class LilySpeaksViewModel
    @Inject
    constructor(
        private val lilySpeaks: LilySpeaks,
    ) : ViewModel() {
        val enabled: StateFlow<Boolean> = lilySpeaks.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, true)

        fun set(value: Boolean) {
            viewModelScope.launch { lilySpeaks.setEnabled(value) }
        }
    }
