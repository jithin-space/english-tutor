package io.github.jithinspace.englishtutor.data.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells the app that the server no longer accepts this phone's token (revoked, or the account was switched off), so
 * it can go back to the Connect page and say why (#132).
 */
@Singleton
class AuthState
    @Inject
    constructor() {
        private val refused = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        private val notice = MutableStateFlow(false)
        private val consent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** One event each time a request is answered with 401. */
        val tokenRefused: SharedFlow<Unit> = refused.asSharedFlow()

        /** True from a refused token until the learner has joined again; the Connect page shows its line. */
        val signedOutNotice: StateFlow<Boolean> = notice.asStateFlow()

        /** One event each time the server answered 403 `consent_required`: the app shows the consent page (#114). */
        val consentRequired: SharedFlow<Unit> = consent.asSharedFlow()

        fun onConsentRequired() {
            consent.tryEmit(Unit)
        }

        fun onTokenRefused() {
            notice.value = true
            refused.tryEmit(Unit)
        }

        fun clearNotice() {
            notice.value = false
        }
    }
