package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.profile.Profile
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WordingTipsState(
    /** Null until loaded, and from an older server: the switch is then not shown. */
    val enabled: Boolean? = null,
    /** True after a change the server did not take: the switch is back where it was. */
    val failed: Boolean = false,
)

/** The "Wording tips" switch in Settings (#265): gentle tips about how the learner phrases things. */
@HiltViewModel
class WordingTipsViewModel
    @Inject
    constructor(
        private val repository: ProfileRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(WordingTipsState())
        val state: StateFlow<WordingTipsState> = _state.asStateFlow()

        /** The profile as the server last had it: a save sends all of it, and anything left out is cleared. */
        private var profile: Profile? = null

        init {
            viewModelScope.launch {
                (repository.load() as? Outcome.Success)?.value?.let(::take)
            }
        }

        fun set(enabled: Boolean) {
            val current = profile ?: return
            _state.update { WordingTipsState(enabled = enabled) }
            viewModelScope.launch {
                when (val result = repository.save(current.copy(wordingTips = enabled))) {
                    is Outcome.Success -> take(result.value)
                    is Outcome.Failure -> _state.value = WordingTipsState(enabled = current.wordingTips, failed = true)
                }
            }
        }

        private fun take(loaded: Profile) {
            profile = loaded
            _state.value = WordingTipsState(enabled = loaded.wordingTips)
        }
    }
