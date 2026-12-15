package io.github.jithinspace.englishtutor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.feedback.FeedbackRepository
import io.github.jithinspace.englishtutor.data.focus.FocusRepository
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isConfigured: Boolean = true,
    /** Null until the first answer, and after a failed load. */
    val stats: PracticeStats? = null,
    val focusAreas: List<FocusArea> = emptyList(),
    /** Index of the focus area whose tip is open, or null. */
    val openArea: Int? = null,
    /** Server host to show "Connected to ..." for, right after Settings saved a working connection. */
    val connectedHost: String? = null,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
        focus: FocusRepository,
        settings: SettingsRepository,
        private val notice: ConnectionNotice,
        private val feedback: FeedbackRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HomeUiState())
        val state: StateFlow<HomeUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                settings.isConfigured.collect { configured -> _state.update { it.copy(isConfigured = configured) } }
            }
            viewModelScope.launch {
                notice.host.collect { host -> _state.update { it.copy(connectedHost = host) } }
            }
            viewModelScope.launch {
                focus.areas.collect { areas -> _state.update { it.copy(focusAreas = areas, openArea = null) } }
            }
        }

        /**
         * Reloads the streak (the screen calls this whenever it comes back into view). A failure keeps what is
         * shown, because the streak is nice to have, not essential.
         */
        fun refresh() {
            viewModelScope.launch {
                val result = repository.stats()
                if (result is Outcome.Success) _state.update { it.copy(stats = result.value) }
            }
            // Feedback that could not go out earlier is tried again whenever Home comes back into view.
            viewModelScope.launch { feedback.flush() }
        }

        fun dismissNotice() = notice.clear()

        fun closeArea() {
            _state.update { it.copy(openArea = null) }
        }

        /** Opens the tip of this area, or closes it when it is already open: only one is open at a time. */
        fun toggleArea(index: Int) {
            _state.update { it.copy(openArea = if (it.openArea == index) null else index) }
        }
    }
