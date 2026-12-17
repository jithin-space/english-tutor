package io.github.jithinspace.englishtutor.data.auth

import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject

/** Who is signed in on this phone, and how to sign out. */
interface AccountRepository {
    /** The name the server gave this person when the phone joined, or null (an owner token that was pasted). */
    suspend fun displayName(): String?

    /** The server's host, for "Signed in at ...". */
    suspend fun host(): String?

    /**
     * Ends this phone's token on the server when it can, and always removes it from the phone. Returns true when
     * the server was told, false when it could not be reached (the phone is signed out all the same).
     * Only a phone that joined with an invite code has a token of its own to end. A pasted token (the owner's
     * `API_TOKEN`) is shared by the owner's other devices, so it is only forgotten here and never revoked.
     */
    suspend fun signOut(): Boolean
}

class DefaultAccountRepository
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : AccountRepository {
        override suspend fun displayName(): String? = settings.displayName()

        override suspend fun host(): String? = settings.serverUrl()?.toHttpUrlOrNull()?.host

        override suspend fun signOut(): Boolean {
            val server = settings.serverSettings()
            val ownToken = settings.displayName() != null
            val told =
                server != null &&
                    ownToken &&
                    try {
                        withTimeout(
                            TIMEOUT_MS,
                        ) { apiFactory.createAnonymous(server.baseUrl).logout("Bearer ${server.token}") }
                        true
                    } catch (_: TimeoutCancellationException) {
                        false
                    } catch (_: Exception) {
                        false // offline, or the token was already refused: either way it is removed here
                    }
            settings.clearToken()
            return told
        }

        private companion object {
            const val TIMEOUT_MS = 5_000L
        }
    }
