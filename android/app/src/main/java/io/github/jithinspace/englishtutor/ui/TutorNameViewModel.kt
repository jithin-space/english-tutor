package io.github.jithinspace.englishtutor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.TutorNameHolder
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Loads the learner's profile once, so every screen can show the tutor's real name. */
@HiltViewModel
class TutorNameViewModel
    @Inject
    constructor(
        holder: TutorNameHolder,
        profiles: ProfileRepository,
    ) : ViewModel() {
        val name: StateFlow<String?> = holder.name

        init {
            // A failure is fine: the screens keep the built-in name. The repository fills the holder on success.
            viewModelScope.launch { profiles.load() }
        }
    }
