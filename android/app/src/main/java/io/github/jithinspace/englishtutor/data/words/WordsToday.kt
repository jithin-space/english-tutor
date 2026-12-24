package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.TodayWord
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.api.WordsTodayDto
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/** Today's three words (#198). Null for "show nothing": no words yet, the feature off, an old server, a failure. */
interface WordsSource {
    suspend fun today(): TodayWords?
}

class ServerWordsSource
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : WordsSource {
        override suspend fun today(): TodayWords? {
            val server = settings.serverSettings() ?: return null
            return try {
                apiFactory.create(server).wordsToday().toModel()
            } catch (_: HttpException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: SerializationException) {
                null
            }
        }
    }

/** A word without text cannot be shown, and no words (or a total of 0) means nothing to show. */
fun WordsTodayDto.toModel(): TodayWords? {
    val shown = words.filter { it.word.isNotBlank() }.map { TodayWord(it.word, it.meaning, it.example, it.said) }
    return if (shown.isEmpty() || total <= 0) null else TodayWords(shown, said, total, weekSaid, weekTotal)
}
