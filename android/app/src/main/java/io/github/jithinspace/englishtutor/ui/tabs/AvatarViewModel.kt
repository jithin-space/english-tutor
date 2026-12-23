package io.github.jithinspace.englishtutor.ui.tabs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The learner's name from the profile, for the avatar's initial. Empty until it loads, and when it cannot. */
@HiltViewModel
class AvatarViewModel
    @Inject
    constructor(
        repository: ProfileRepository,
    ) : ViewModel() {
        private val _name = MutableStateFlow("")
        val name: StateFlow<String> = _name.asStateFlow()

        init {
            viewModelScope.launch {
                val loaded = repository.load()
                if (loaded is Outcome.Success) _name.value = loaded.value.displayName
            }
        }
    }
