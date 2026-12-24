package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the "Your data" rows tell the learner after a tap. */
enum class DataMessage {
    ExportSaved,
    ExportNotSaved,
    ExportFailed,
    EraseOffline,
    EraseOwner,
    EraseFailed,
}

data class DataUiState(
    val busy: Boolean = false,
    val message: DataMessage? = null,
    /** True once the server erased everything and the phone forgot its sign-in: the screen leaves for Connect. */
    val erased: Boolean = false,
)

/** "Export my data" and "Erase everything" in Settings: the promise the consent page makes (#309). */
@HiltViewModel
class DataViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(DataUiState())
        val state: StateFlow<DataUiState> = _state.asStateFlow()

        /** Fetches the export and hands its text to [write], which saves it where the learner chose (true: saved). */
        fun export(write: suspend (String) -> Boolean) {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, message = null) }
            viewModelScope.launch {
                val message =
                    when (val outcome = repository.exportData()) {
                        is Outcome.Success ->
                            if (write(
                                    outcome.value,
                                )
                            ) {
                                DataMessage.ExportSaved
                            } else {
                                DataMessage.ExportNotSaved
                            }
                        is Outcome.Failure -> DataMessage.ExportFailed
                    }
                _state.update { it.copy(busy = false, message = message) }
            }
        }

        /** Erases the account on the server first; only when that worked does the phone forget its sign-in. */
        fun erase() {
            if (_state.value.busy) return
            _state.update { it.copy(busy = true, message = null) }
            viewModelScope.launch {
                when (val outcome = repository.eraseAccount()) {
                    is Outcome.Success -> _state.update { it.copy(busy = false, erased = true) }
                    is Outcome.Failure -> _state.update { it.copy(busy = false, message = eraseMessage(outcome.error)) }
                }
            }
        }

        fun messageShown() = _state.update { it.copy(message = null) }

        private fun eraseMessage(error: TutorError): DataMessage =
            when (error) {
                TutorError.OwnerAccount -> DataMessage.EraseOwner
                TutorError.Network, TutorError.Timeout, TutorError.NotConfigured -> DataMessage.EraseOffline
                else -> DataMessage.EraseFailed
            }
    }
