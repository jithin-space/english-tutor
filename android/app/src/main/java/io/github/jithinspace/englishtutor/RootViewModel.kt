package io.github.jithinspace.englishtutor

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.auth.IncomingInvite
import io.github.jithinspace.englishtutor.data.auth.InviteInbox
import io.github.jithinspace.englishtutor.data.consent.ConsentRepository
import io.github.jithinspace.englishtutor.data.consent.OnboardingStatus
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

enum class StartStep { Connect, Consent, Welcome, Home }

private const val STATUS_TIMEOUT_MILLIS = 3_000L

/** Decides where the app opens: the Connect page until a server address and token are saved. */
@HiltViewModel
class RootViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val authState: AuthState,
        private val consent: ConsentRepository,
        private val inbox: InviteInbox,
    ) : ViewModel() {
        suspend fun isConfigured(): Boolean = settings.isConfigured.first()

        /** Where the app opens: Connect until a server is saved, then consent, the welcome flow, or Home. */
        suspend fun startStep(): StartStep {
            if (!isConfigured()) return StartStep.Connect
            // A slow or missing answer must not keep the learner from Home: the server refuses what needs consent.
            val status = withTimeoutOrNull(STATUS_TIMEOUT_MILLIS) { onboarding() } ?: OnboardingStatus()
            return when {
                status.needsConsent -> StartStep.Consent
                status.needsWelcome -> StartStep.Welcome
                else -> StartStep.Home
            }
        }

        /** An invite link opened the app (#268). */
        val incomingInvite: StateFlow<IncomingInvite?> get() = inbox.incoming

        fun takeInvite(): IncomingInvite? = inbox.take()

        /** One event each time the server refused this phone's token. */
        val tokenRefused: SharedFlow<Unit> get() = authState.tokenRefused

        /** One event each time the server asked for the learner's consent (#114). */
        val consentRequired: SharedFlow<Unit> get() = authState.consentRequired

        /** Where this learner stands: not yet agreed to the data notice, or not yet through the welcome flow. */
        suspend fun onboarding(): OnboardingStatus = consent.status()

        /** The token is no good any more: forget it, so the phone is not "connected" to a server that refuses it. */
        suspend fun forgetToken() = settings.clearToken()
    }
