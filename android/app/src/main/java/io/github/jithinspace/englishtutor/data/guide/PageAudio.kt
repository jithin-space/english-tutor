package io.github.jithinspace.englishtutor.data.guide

import io.github.jithinspace.englishtutor.data.ReplyAudio
import io.github.jithinspace.englishtutor.data.api.SpeakDto
import io.github.jithinspace.englishtutor.data.api.SpeakOutDto
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/** One word of a spoken line and when it is said, in ms from the start of the audio. */
data class SpokenWord(
    val word: String,
    val startMs: Int,
    val endMs: Int,
)

/** A line of Lily's voice: the audio and, when the server had them, the word times (null: highlight the line). */
class SpokenLine(
    val audio: ReplyAudio,
    val words: List<SpokenWord>?,
)

/** Lily's voice outside a session (#300). Null on any failure: the page then stays silent and still works. */
interface PageAudio {
    suspend fun load(text: String): SpokenLine?
}

@Singleton
class ServerPageAudio
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : PageAudio {
        // The same words come back on the next visit; the server has 150 lines a day per person, so keep a few.
        private val cache = LinkedHashMap<String, SpokenLine>()

        @Volatile private var failedAt = 0L

        @Volatile private var failures = 0

        override suspend fun load(text: String): SpokenLine? {
            val kept = synchronized(cache) { cache[text] }
            if (kept != null) return kept
            // One failed line must not silence the rest of a page: only a run of failures (voice down, daily limit, no
            // connection) rests the voice, so it is not asked again at every page open.
            val now = System.currentTimeMillis()
            val resting = failures >= MAX_FAILURES && now - failedAt < RETRY_AFTER_MILLIS
            val line = if (resting) null else fetch(text)
            if (line == null) {
                if (!resting) {
                    failures++
                    failedAt = now
                }
                return null
            }
            failures = 0
            synchronized(cache) {
                cache[text] = line
                if (cache.size > CACHE_LINES) cache.remove(cache.keys.first())
            }
            return line
        }

        private suspend fun fetch(text: String): SpokenLine? {
            val server = settings.serverSettings() ?: return null
            return try {
                apiFactory.create(server).speak(SpeakDto(text)).toLine(text)
            } catch (_: HttpException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private companion object {
            const val CACHE_LINES = 20
            const val RETRY_AFTER_MILLIS = 60_000L
            const val MAX_FAILURES = 3
        }
    }

internal fun SpeakOutDto.toLine(text: String): SpokenLine? {
    if (audioBase64.isBlank()) return null
    val bytes = Base64.getDecoder().decode(audioBase64)
    return SpokenLine(
        audio = ReplyAudio(bytes, audioFormat, text = text),
        words = words?.map { SpokenWord(it.word, it.startMs, it.endMs) }?.takeIf { it.isNotEmpty() },
    )
}
