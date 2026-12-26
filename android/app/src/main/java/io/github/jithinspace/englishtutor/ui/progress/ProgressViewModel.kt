package io.github.jithinspace.englishtutor.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.PracticeStats
import io.github.jithinspace.englishtutor.data.TutorRepository
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.ui.profile.shownTarget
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
    /** The daily goal from the profile (5, 10 or 15 minutes); null when none is chosen: no line on the bars. */
    val targetMinutes: Int? = null,
) {
    val isFirstDay: Boolean get() = loaded && stats != null && stats.totalSessions == 0
}

@HiltViewModel
class ProgressViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
        private val profile: ProfileRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ProgressUiState())
        val state: StateFlow<ProgressUiState> = _state.asStateFlow()

        /** Called whenever the screen comes into view; a failure keeps what is shown. */
        fun refresh() {
            if (_state.value.loading) return
            _state.update { it.copy(loading = true) }
            viewModelScope.launch {
                launch { loadTarget() }
                when (val result = repository.stats()) {
                    is Outcome.Success ->
                        _state.update { it.copy(stats = result.value, loaded = true, loading = false) }
                    is Outcome.Failure -> _state.update { it.copy(loaded = true, loading = false) }
                }
            }
        }

        /** The goal is only a line on the bars: when the profile cannot be read, the bars simply have no line. */
        private suspend fun loadTarget() {
            val goal = (profile.load() as? Outcome.Success)?.value?.dailyTargetMinutes?.takeIf { it > 0 }
            _state.update { it.copy(targetMinutes = shownTarget(goal)) }
        }
    }
