package io.github.jithinspace.englishtutor.data.consent

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.ConsentDto
import io.github.jithinspace.englishtutor.data.api.TutorApi
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject

/** The version of the data notice this app shows. The server asks again when its own version moves past it. */
const val NOTICE_VERSION = 2

/** What a learner still has to do before practising: agree to the data notice, and see the welcome flow. */
data class OnboardingStatus(
    val needsConsent: Boolean = false,
    val needsWelcome: Boolean = false,
)

interface ConsentRepository {
    /**
     * What the server says is still open for this learner. A failed check says nothing is open: the server refuses
     * the first call that needs consent, and the app shows the page then.
     */
    suspend fun status(): OnboardingStatus

    /** Saves that the learner read the notice and is 18 or older. */
    suspend fun accept(): Outcome<Unit>
}

class DefaultConsentRepository
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : ConsentRepository {
        override suspend fun status(): OnboardingStatus {
            val outcome = call { it.profile() }
            if (outcome !is Outcome.Success) return OnboardingStatus()
            return OnboardingStatus(
                needsConsent = outcome.value.consentVersion == null,
                needsWelcome = outcome.value.welcomedAt == null,
            )
        }

        override suspend fun accept(): Outcome<Unit> =
            call { it.giveConsent(ConsentDto(version = NOTICE_VERSION, adultConfirmed = true)) }

        private suspend fun <T> call(block: suspend (TutorApi) -> T): Outcome<T> {
            val server = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(block(apiFactory.create(server)))
            } catch (e: HttpException) {
                Outcome.Failure(TutorError.Server(e.code(), null))
            } catch (_: SocketTimeoutException) {
                Outcome.Failure(TutorError.Timeout)
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Server(code = 0, detail = null))
            }
        }
    }
