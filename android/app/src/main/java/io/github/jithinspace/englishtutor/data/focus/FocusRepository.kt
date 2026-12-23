package io.github.jithinspace.englishtutor.data.focus

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.patternLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** The focus areas from the last finished session, kept on the phone for the Home screen. */
interface FocusRepository {
    val areas: Flow<List<FocusArea>>

    /** Replaces the saved areas with those of [summary]: its error patterns, else its "focus next" lines. */
    suspend fun replaceWith(summary: SessionSummary)
}

/** Picks up to [MAX_AREAS] areas from a finished session. */
fun focusAreasOf(summary: SessionSummary): List<FocusArea> {
    val fromErrors =
        summary.errors.map { FocusArea(shortTitle(it.pattern), it.example, it.fix, detailFor(it.pattern)) }
    val fromFocus =
        summary.focusNext.mapIndexed { index, text ->
            val title = summary.focusTitles.getOrNull(index)?.takeIf { it.isNotBlank() } ?: shortTitle(text)
            FocusArea(title, detail = text.trim().takeIf { it != title }.orEmpty())
        }
    return fromErrors.ifEmpty { fromFocus }.filter { it.title.isNotBlank() }.take(MAX_AREAS)
}

/** The first [TITLE_WORDS] words of [text]: a chip title when the server did not send a short one. */
internal fun shortTitle(text: String): String =
    text
        .trim()
        .split(Regex("\\s+"))
        .take(TITLE_WORDS)
        .joinToString(" ")

private fun detailFor(text: String): String = text.trim().takeIf { it != shortTitle(it) }.orEmpty()

private const val TITLE_WORDS = 3

const val MAX_AREAS = 3

@Serializable
private data class StoredArea(
    val title: String,
    val example: String = "",
    val fix: String = "",
    val detail: String = "",
)

class DataStoreFocusRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : FocusRepository {
        private val json = Json { ignoreUnknownKeys = true }

        override val areas: Flow<List<FocusArea>> =
            dataStore.data.map { prefs -> prefs[KEY]?.let(::decode).orEmpty() }

        override suspend fun replaceWith(summary: SessionSummary) {
            val areas = focusAreasOf(summary)
            if (areas.isEmpty()) return // keep the old ones rather than show nothing
            val stored = areas.map { StoredArea(it.title, it.example, it.fix, it.detail) }
            dataStore.edit { it[KEY] = json.encodeToString(stored) }
        }

        private fun decode(text: String): List<FocusArea> =
            try {
                json.decodeFromString<List<StoredArea>>(text).map {
                    // Areas saved by an older build may still hold a raw code ("question_word_order").
                    FocusArea(patternLabel(it.title), it.example, it.fix, it.detail)
                }
            } catch (_: SerializationException) {
                emptyList()
            }

        private companion object {
            val KEY = stringPreferencesKey("focus_areas")
        }
    }
