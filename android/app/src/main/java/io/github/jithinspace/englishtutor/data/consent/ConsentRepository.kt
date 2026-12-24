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

/**
 * The version of the old five-point notice. Only an older server (one without `GET /me/keeps`) is shown that page, and
 * it is the only one this version is recorded for: the app records the version whose words it showed, never another.
 */
const val LEGACY_NOTICE_VERSION = 2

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

    /** The notice's words, and the version they belong to. A server that does not know the page answers 404. */
    suspend fun keeps(): Outcome<Keeps>

    /** Saves that the learner read notice [version] and is 18 or older. */
    suspend fun accept(version: Int): Outcome<Unit>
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

        override suspend fun keeps(): Outcome<Keeps> = call { it.keeps().toKeeps() }

        override suspend fun accept(version: Int): Outcome<Unit> =
            call { it.giveConsent(ConsentDto(version = version, adultConfirmed = true)) }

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
