package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.KeepWorkingState
import io.github.jithinspace.englishtutor.data.api.FocusOutDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** The pattern to keep working on (#203). Null for "show nothing": none, an old server, a failure. */
interface KeepWorkingSource {
    suspend fun current(): KeepWorking?
}

class ServerKeepWorkingSource
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : KeepWorkingSource {
        override suspend fun current(): KeepWorking? {
            val server = settings.serverSettings() ?: return null
            return try {
                apiFactory.create(server).focus().toModel()
            } catch (_: HttpException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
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
