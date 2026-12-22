package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.EarlyReplies
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "Faster replies" switch (ADR 0005, phase 2), off by default. */
@HiltViewModel
class EarlyRepliesViewModel
    @Inject
    constructor(
        private val earlyReplies: EarlyReplies,
    ) : ViewModel() {
        val enabled: StateFlow<Boolean> = earlyReplies.enabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun set(value: Boolean) {
            viewModelScope.launch { earlyReplies.setEnabled(value) }
        }
    }
