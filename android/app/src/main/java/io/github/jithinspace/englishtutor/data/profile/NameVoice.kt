package io.github.jithinspace.englishtutor.data.profile

import io.github.jithinspace.englishtutor.audio.Player
import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.api.NameSpeakInDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.Base64
import javax.inject.Inject

/** What came of "Hear it". */
enum class NameHeard {
    Played,

    /** The server could not say it (not English letters, or the voice could not make it). */
    NotSpeakable,

    /** The server's daily limit for this was reached. */
    LimitReached,
    Offline,
    Failed,
}

/** Says the learner's name (or the spelling they typed for it) aloud, so they can check how it sounds. */
interface NameVoice {
    suspend fun hear(sound: String): NameHeard
}

/** `POST /me/name/speak`, then plays the answer. No audio is kept on the phone or on the server. */
class ServerNameVoice
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
        private val player: Player,
    ) : NameVoice {
        override suspend fun hear(sound: String): NameHeard {
            val server = settings.serverSettings() ?: return NameHeard.Failed
            return when (val got = fetch(server, sound)) {
                is Fetched.Audio -> {
                    player.play(got.audio)
                    NameHeard.Played
                }
                is Fetched.Problem -> got.heard
            }
        }

        private suspend fun fetch(
            server: ServerSettings,
            sound: String,
        ): Fetched =
            try {
                val out = apiFactory.create(server).speakName(NameSpeakInDto(sound))
                val data = out.audioBase64
                if (data.isNullOrBlank()) {
                    Fetched.Problem(NameHeard.NotSpeakable)
                } else {
                    Fetched.Audio(ReplyAudio(Base64.getDecoder().decode(data), out.audioFormat ?: FORMAT))
                }
            } catch (e: HttpException) {
                Fetched.Problem(heardFor(e.code()))
            } catch (_: IOException) {
                Fetched.Problem(NameHeard.Offline)
            } catch (_: SerializationException) {
                Fetched.Problem(NameHeard.Failed)
            } catch (_: IllegalArgumentException) {
                Fetched.Problem(NameHeard.Failed)
            }

        private fun heardFor(code: Int): NameHeard =
            when (code) {
                HTTP_UNPROCESSABLE -> NameHeard.NotSpeakable
                HTTP_TOO_MANY -> NameHeard.LimitReached
                else -> NameHeard.Failed
            }

        private sealed interface Fetched {
            data class Audio(
                val audio: ReplyAudio,
            ) : Fetched

            data class Problem(
                val heard: NameHeard,
            ) : Fetched
        }

        private companion object {
            const val FORMAT = "mp3"
            const val HTTP_UNPROCESSABLE = 422
            const val HTTP_TOO_MANY = 429
        }
    }

private val ENGLISH_SOUND = Regex("""^[A-Za-z]+(?:[ '.\-]{1,2}[A-Za-z]+)*\.?$""")
private const val SOUND_MAX = 40

/** The server's rule for a spelling it will say: English letters, a few separators, 1 to 40 characters. */
fun isEnglishSound(text: String): Boolean {
    val sound = text.trim().replace('\u2019', '\'')
    return sound.length in 1..SOUND_MAX && ENGLISH_SOUND.matches(sound)
}
