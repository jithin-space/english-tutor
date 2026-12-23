package io.github.jithinspace.englishtutor

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Decides where the app opens: the Connect page until a server address and token are saved. */
@HiltViewModel
class RootViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val authState: AuthState,
        private val consent: ConsentRepository,
    ) : ViewModel() {
        suspend fun isConfigured(): Boolean = settings.isConfigured.first()

        /** One event each time the server refused this phone's token. */
        val tokenRefused: SharedFlow<Unit> get() = authState.tokenRefused

        /** One event each time the server asked for the learner's consent (#114). */
        val consentRequired: SharedFlow<Unit> get() = authState.consentRequired

        /** True when this learner has not agreed to the data notice yet. */
        suspend fun needsConsent(): Boolean = consent.needsConsent()

        /** The token is no good any more: forget it, so the phone is not "connected" to a server that refuses it. */
        suspend fun forgetToken() = settings.clearToken()
    }
