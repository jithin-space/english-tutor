package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TodayWord
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.api.TutorApiFactory
import io.github.jithinspace.englishtutor.data.api.WordsTodayDto
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/**
 * Today's three words (#198). Success(null) is the server saying there are none (the card goes); a failure (old server,
 * no network) is a Failure, so the card that is shown stays.
 */
interface WordsSource {
    suspend fun today(): Outcome<TodayWords?>
}

class ServerWordsSource
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val apiFactory: TutorApiFactory,
    ) : WordsSource {
        override suspend fun today(): Outcome<TodayWords?> {
            val server = settings.serverSettings() ?: return Outcome.Failure(TutorError.NotConfigured)
            return try {
                Outcome.Success(apiFactory.create(server).wordsToday().toModel())
            } catch (_: HttpException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: IOException) {
                Outcome.Failure(TutorError.Network)
            } catch (_: SerializationException) {
                Outcome.Failure(TutorError.Network)
            }
        }
    }

/** A word without text cannot be shown, and no words (or a total of 0) means nothing to show. */
fun WordsTodayDto.toModel(): TodayWords? {
    val shown = words.filter { it.word.isNotBlank() }.map { TodayWord(it.word, it.meaning, it.example, it.said) }
    return if (shown.isEmpty() || total <= 0) null else TodayWords(shown, said, total, weekSaid, weekTotal)
}
