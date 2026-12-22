package io.github.jithinspace.englishtutor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.TutorNameHolder
import io.github.jithinspace.englishtutor.data.profile.ProfileRepository
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Keeps the tutor's real name in step with who is connected, so every screen can show it. */
@HiltViewModel
class TutorNameViewModel
    @Inject
    constructor(
        private val holder: TutorNameHolder,
        private val profiles: ProfileRepository,
        settings: SettingsRepository,
    ) : ViewModel() {
        val name: StateFlow<String?> = holder.name

        init {
            viewModelScope.launch {
                // Signed out or token refused: forget the name. Connected (again): load this person's own.
                settings.isConfigured.distinctUntilChanged().collect { configured ->
                    if (configured) {
                        // A failure is fine: the screens keep the built-in name.
                        profiles.load()
                    } else {
                        holder.clear()
                    }
                }
            }
        }
    }
