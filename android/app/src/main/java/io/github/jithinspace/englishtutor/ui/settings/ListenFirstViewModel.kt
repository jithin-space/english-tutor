package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.ListenFirst
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "Listen first" switch (#256): off by default; read by the talk screen, changed in Settings. */
@HiltViewModel
class ListenFirstViewModel
    @Inject
    constructor(
        private val listenFirst: ListenFirst,
    ) : ViewModel() {
        val enabled: StateFlow<Boolean> = listenFirst.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun set(value: Boolean) {
            viewModelScope.launch { listenFirst.setEnabled(value) }
        }
    }
