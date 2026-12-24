package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.words.KeepWorkingSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The pattern for Home's "Keep working on" card (#203). Null: show nothing. */
@HiltViewModel
class KeepWorkingViewModel
    @Inject
    constructor(
        private val source: KeepWorkingSource,
    ) : ViewModel() {
        private val _focus = MutableStateFlow<KeepWorking?>(null)
        val focus: StateFlow<KeepWorking?> = _focus.asStateFlow()

        /** Called whenever Home comes back into view. */
        fun refresh() {
            viewModelScope.launch {
                // "None" from the server removes the card; a failed load keeps the one that is shown.
                val loaded = source.current()
                if (loaded is Outcome.Success) _focus.value = loaded.value
            }
        }
    }
