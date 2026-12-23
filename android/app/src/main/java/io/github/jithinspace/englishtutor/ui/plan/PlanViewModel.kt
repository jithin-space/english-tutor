package io.github.jithinspace.englishtutor.ui.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.LearnerPlan
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlanUiState(
    val loading: Boolean = true,
    /** Null while loading and after a failed load. */
    val plan: LearnerPlan? = null,
    val failed: Boolean = false,
) {
    /** A plan with nothing in it yet: a new learner, or an old server. */
    val isEmpty: Boolean get() = plan != null && plan.steps.isEmpty() && plan.focusSkill == null
}

/** Lily's plan as read-only text: one card for "What's my plan?" and a list in Settings for people who cannot speak. */
@HiltViewModel
class PlanViewModel
    @Inject
    constructor(
        private val repository: TutorRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(PlanUiState())
        val state: StateFlow<PlanUiState> = _state.asStateFlow()

        init {
            load()
        }

        fun load() {
            _state.update { it.copy(loading = true, failed = false) }
            viewModelScope.launch {
                when (val result = repository.plan()) {
                    is Outcome.Success -> _state.value = PlanUiState(loading = false, plan = result.value)
                    is Outcome.Failure -> _state.value = PlanUiState(loading = false, failed = true)
                }
            }
        }
    }
