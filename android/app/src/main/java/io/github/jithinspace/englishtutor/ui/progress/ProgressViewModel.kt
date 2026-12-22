package io.github.jithinspace.englishtutor.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** How a rate moved from last week to this week. Fewer fillers and restarts is better. */
enum class Trend { Better, Steady, Worse, Unknown }

/** A change of less than this many per 100 words counts as steady. */
private const val STEADY_BAND = 0.5

fun trendOf(
    lastWeek: Double?,
    thisWeek: Double?,
): Trend =
    when {
        lastWeek == null || thisWeek == null -> Trend.Unknown
        thisWeek < lastWeek - STEADY_BAND -> Trend.Better
        thisWeek > lastWeek + STEADY_BAND -> Trend.Worse
        else -> Trend.Steady
    }

data class ProgressUiState(
    /** Null until the first answer, and after a failed load. */
    val stats: PracticeStats? = null,
    val loaded: Boolean = false,
    /** True while a load is running, so the screen can show it instead of an empty page. */
    val loading: Boolean = false,
) {
    val isFirstDay: Boolean get() = loaded && stats != null && stats.totalSessions == 0
}

@HiltViewModel
class ProgressViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ProgressUiState())
        val state: StateFlow<ProgressUiState> = _state.asStateFlow()

        /** Called whenever the screen comes into view; a failure keeps what is shown. */
        fun refresh() {
            if (_state.value.loading) return
            _state.update { it.copy(loading = true) }
            viewModelScope.launch {
                when (val result = repository.stats()) {
                    is Outcome.Success ->
                        _state.update { it.copy(stats = result.value, loaded = true, loading = false) }
                    is Outcome.Failure -> _state.update { it.copy(loaded = true, loading = false) }
                }
            }
        }
    }
