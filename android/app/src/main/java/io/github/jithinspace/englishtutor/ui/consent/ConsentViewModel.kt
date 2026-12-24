package io.github.jithinspace.englishtutor.ui.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConsentUiState(
    val adult: Boolean = false,
    val agreed: Boolean = false,
    val saving: Boolean = false,
    val error: TutorError? = null,
    val done: Boolean = false,
    /** The point whose full sentence is showing; only one at a time. */
    val open: ConsentPoint? = null,
) {
    /** Both ticks are needed; nothing is saved without them. */
    val canContinue: Boolean get() = adult && agreed && !saving && !done
}

/**
 * The consent page (#114, #266): five points to read, two ticks, then one save. A failed save keeps the ticks so the
 * learner can try again.
 */
@HiltViewModel
class ConsentViewModel
    @Inject
    constructor(
        private val repository: ConsentRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ConsentUiState())
        val state: StateFlow<ConsentUiState> = _state.asStateFlow()

        fun onAdultChange(value: Boolean) = _state.update { it.copy(adult = value, error = null) }

        fun onAgreedChange(value: Boolean) = _state.update { it.copy(agreed = value, error = null) }

        /** Opens [point]'s full sentence, or closes it when it is already open; any other point closes. */
        fun onTogglePoint(point: ConsentPoint) =
            _state.update { it.copy(open = point.takeIf { _ -> it.open != point }) }

        fun onContinue() {
            if (!_state.value.canContinue) return
            _state.update { it.copy(saving = true, error = null) }
            viewModelScope.launch {
                when (val outcome = repository.accept()) {
                    is Outcome.Success -> _state.update { it.copy(saving = false, done = true) }
                    is Outcome.Failure -> _state.update { it.copy(saving = false, error = outcome.error) }
                }
            }
        }
    }
