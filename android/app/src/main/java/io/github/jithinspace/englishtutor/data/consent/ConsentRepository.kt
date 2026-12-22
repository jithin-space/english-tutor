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
const val NOTICE_VERSION = 1

interface ConsentRepository {
    /**
     * True when the server has no consent saved for this learner yet. A failed check says false: the server
     * refuses the first call that needs consent, and the app shows the page then.
     */
    suspend fun needsConsent(): Boolean

    /** Saves that the learner read the notice and is 18 or older. */
    suspend fun accept(): Outcome<Unit>
}

class DefaultConsentRepository
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : ConsentRepository {
        override suspend fun needsConsent(): Boolean {
            val outcome = call { it.profile() }
            return outcome is Outcome.Success && outcome.value.consentVersion == null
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
