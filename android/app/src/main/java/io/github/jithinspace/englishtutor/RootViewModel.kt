package io.github.jithinspace.englishtutor

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Decides where the app opens: the Connect page until a server address and token are saved. */
@HiltViewModel
class RootViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        suspend fun isConfigured(): Boolean = settings.isConfigured.first()
    }
