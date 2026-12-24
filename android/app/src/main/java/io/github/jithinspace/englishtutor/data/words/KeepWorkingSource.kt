package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.KeepWorkingState
import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.FocusOutDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/**
 * The pattern to keep working on (#203). Success(null) is the server saying there is none (the card goes); a failure
 * (old server, no network) is a Failure, so the card that is shown stays.
 */
interface KeepWorkingSource {
    suspend fun current(): Outcome<KeepWorking?>
}

class ServerKeepWorkingSource
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : KeepWorkingSource {
        override suspend fun current(): Outcome<KeepWorking?> {
            val server = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(apiFactory.create(server).focus().toModel())
            } catch (_: HttpException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Network)
            }
        }
    }

/** A pattern without a title cannot be shown; a state this app does not know is not offered. */
fun FocusOutDto.toModel(): KeepWorking? {
    val item = focus?.takeIf { it.title.isNotBlank() } ?: return null
    val state =
        when (item.state) {
            "working" -> KeepWorkingState.Working
            "came_back" -> KeepWorkingState.CameBack
            else -> return null
        }
    return KeepWorking(item.title, state, item.why, item.example, item.fix, item.talks)
}
