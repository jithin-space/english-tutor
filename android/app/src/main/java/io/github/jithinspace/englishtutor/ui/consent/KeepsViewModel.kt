package io.github.jithinspace.englishtutor.ui.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.consent.Keeps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface KeepsState {
    data object Loading : KeepsState

    data class Loaded(
        val keeps: Keeps,
    ) : KeepsState

    /** Offline, an older server without the page, or a server error: a plain message and "Try again". */
    data object Failed : KeepsState
}

/** Settings > "What Lilibo keeps": the same words as the consent page, read from the server each time. */
@HiltViewModel
class KeepsViewModel
    @Inject
    constructor(
        private val repository: ConsentRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow<KeepsState>(KeepsState.Loading)
        val state: StateFlow<KeepsState> = _state.asStateFlow()

        init {
            load()
        }

        fun load() {
            _state.value = KeepsState.Loading
            viewModelScope.launch {
                _state.value =
                    when (val outcome = repository.keeps()) {
                        is Outcome.Success -> KeepsState.Loaded(outcome.value)
                        is Outcome.Failure -> KeepsState.Failed
                    }
            }
        }
    }
