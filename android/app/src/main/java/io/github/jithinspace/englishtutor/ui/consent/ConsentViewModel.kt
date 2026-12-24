package io.github.jithinspace.englishtutor.ui.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.data.consent.LEGACY_NOTICE_VERSION
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which notice the page shows: the server's own words (notice 3 and later), or the old five points. */
sealed interface Notice {
    data object Loading : Notice

    /** The words the server gave, and the version they belong to: the one recorded when the learner agrees. */
    data class Current(
        val keeps: Keeps,
    ) : Notice

    /** An older server without `GET /me/keeps`: the five-point page, recorded as [LEGACY_NOTICE_VERSION]. */
    data object Legacy : Notice

    /** The words could not be loaded (offline, server trouble). Nothing can be agreed to, so nothing is recorded. */
    data object Failed : Notice
}

data class ConsentUiState(
    val notice: Notice = Notice.Loading,
    val adult: Boolean = false,
    val agreed: Boolean = false,
    val saving: Boolean = false,
    val error: TutorError? = null,
    val done: Boolean = false,
    /** The point whose full sentence is showing (old page); only one at a time. */
    val open: ConsentPoint? = null,
    /** "See details": every row shows its full sentence (current page). */
    val details: Boolean = false,
) {
    /**
     * The 18+ tick is needed, and on the old page also "I agree". On the current page tapping "I agree" is the
     * agreement, so only the tick is needed before it. Nothing is saved without the words being on the screen.
     */
    val canContinue: Boolean
        get() =
            !saving && !done &&
                when (notice) {
                    is Notice.Current -> adult
                    Notice.Legacy -> adult && agreed
                    Notice.Loading, Notice.Failed -> false
                }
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

        init {
            load()
        }

        /** Asks the server for the notice's words. A 404 means an older server: the old page, with its old version. */
        fun load() {
            _state.update { it.copy(notice = Notice.Loading) }
            viewModelScope.launch {
                val notice =
                    when (val outcome = repository.keeps()) {
                        is Outcome.Success -> Notice.Current(outcome.value)
                        is Outcome.Failure -> if (outcome.error.isMissingPage()) Notice.Legacy else Notice.Failed
                    }
                _state.update { it.copy(notice = notice) }
            }
        }

        fun onToggleDetails() = _state.update { it.copy(details = !it.details) }

        fun onAdultChange(value: Boolean) = _state.update { it.copy(adult = value, error = null) }

        fun onAgreedChange(value: Boolean) = _state.update { it.copy(agreed = value, error = null) }

        /** Opens [point]'s full sentence, or closes it when it is already open; any other point closes. */
        fun onTogglePoint(point: ConsentPoint) =
            _state.update { it.copy(open = point.takeIf { _ -> it.open != point }) }

        fun onContinue() {
            if (!_state.value.canContinue) return
            _state.update { it.copy(saving = true, error = null) }
            val version =
                when (val notice = _state.value.notice) {
                    is Notice.Current -> notice.keeps.version
                    else -> LEGACY_NOTICE_VERSION
                }
            viewModelScope.launch {
                when (val outcome = repository.accept(version)) {
                    is Outcome.Success -> _state.update { it.copy(saving = false, done = true) }
                    is Outcome.Failure -> _state.update { it.copy(saving = false, error = outcome.error) }
                }
            }
        }
    }

private const val NOT_FOUND = 404
private const val METHOD_NOT_ALLOWED = 405

private fun TutorError.isMissingPage(): Boolean =
    this is TutorError.Server && (code == NOT_FOUND || code == METHOD_NOT_ALLOWED)
