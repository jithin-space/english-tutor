package io.github.jithinspace.englishtutor.data.summary

import io.github.jithinspace.englishtutor.data.HttpErrors
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.SummaryStatusDto
import io.github.jithinspace.englishtutor.data.api.TutorApi
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import io.github.jithinspace.englishtutor.data.toModel
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Ending a talk in the background (#291): it closes at once and the summary is prepared while the learner waits. */
interface SummarySource {
    /** Closes the talk; the summary is then fetched with [status]. */
    suspend fun endInBackground(sessionId: String): Outcome<Unit>

    suspend fun status(sessionId: String): Outcome<SummaryStatus>

    /** After a failed preparation: asks for it again (then poll [status] again). */
    suspend fun retry(sessionId: String): Outcome<Unit>
}

class ServerSummarySource
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : SummarySource {
        private val httpErrors = HttpErrors(Json { ignoreUnknownKeys = true })

        override suspend fun endInBackground(sessionId: String): Outcome<Unit> =
            call {
                it.endInBackground(
                    sessionId,
                )
            }.let { if (it is Outcome.Success) Outcome.Success(Unit) else failure(it) }

        override suspend fun status(sessionId: String): Outcome<SummaryStatus> =
            call { it.summaryStatus(sessionId) }.let {
                if (it is Outcome.Success) Outcome.Success(it.value.toStatus()) else failure(it)
            }

        override suspend fun retry(sessionId: String): Outcome<Unit> =
            call {
                it.retrySummary(
                    sessionId,
                )
            }.let { if (it is Outcome.Success) Outcome.Success(Unit) else failure(it) }

        private fun <T> failure(outcome: Outcome<*>): Outcome<T> = Outcome.Failure((outcome as Outcome.Failure).error)

        private suspend fun <T> call(block: suspend (TutorApi) -> T): Outcome<T> {
            val current = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(block(apiFactory.create(current)))
            } catch (e: HttpException) {
                Outcome.Failure(httpErrors.of(e))
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Server(code = 0, detail = null))
            }
        }
    }

/** `ready` without a result, or a status this app does not know, counts as failed so the learner can try again. */
internal fun SummaryStatusDto.toStatus(): SummaryStatus =
    when (status) {
        "pending" -> SummaryStatus.Pending
        "ready" -> result?.let { SummaryStatus.Ready(it.toModel()) } ?: SummaryStatus.Failed
        else -> SummaryStatus.Failed
    }
