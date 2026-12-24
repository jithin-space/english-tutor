package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.KeepWorking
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

        /** Called whenever Home comes back into view. A failed reload keeps the card that is shown. */
        fun refresh() {
            viewModelScope.launch {
                val loaded = source.current()
                if (loaded != null || _focus.value == null) _focus.value = loaded
            }
        }
    }
