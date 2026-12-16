package io.github.jithinspace.englishtutor.data.topic

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

const val MAX_TOPIC_CHARS = 80
const val MAX_RECENT_TOPICS = 5

/** A topic as typed: one line, single spaces, at most [MAX_TOPIC_CHARS] characters. */
fun cleanTopic(text: String): String =
    text
        .trim()
        .replace(Regex("\\s+"), " ")
        .take(MAX_TOPIC_CHARS)
        .trim()

/** The last topics the learner chose, newest first, kept on the phone only. */
interface RecentTopics {
    val topics: Flow<List<String>>

    suspend fun add(topic: String)

    suspend fun remove(topic: String)
}

class DataStoreRecentTopics
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : RecentTopics {
        private val json = Json { ignoreUnknownKeys = true }

        override val topics: Flow<List<String>> =
            dataStore.data.map { prefs -> prefs[KEY]?.let(::decode).orEmpty() }

        override suspend fun add(topic: String) {
            val clean = cleanTopic(topic)
            if (clean.isEmpty()) return
            dataStore.edit { prefs ->
                val old = prefs[KEY]?.let(::decode).orEmpty()
                val updated = listOf(clean) + old.filterNot { it.equals(clean, ignoreCase = true) }
                prefs[KEY] = json.encodeToString(updated.take(MAX_RECENT_TOPICS))
            }
        }

        override suspend fun remove(topic: String) {
            dataStore.edit { prefs ->
                val old = prefs[KEY]?.let(::decode).orEmpty()
                prefs[KEY] = json.encodeToString(old.filterNot { it == topic })
            }
        }

        private fun decode(text: String): List<String> =
            try {
                json.decodeFromString<List<String>>(text)
            } catch (_: SerializationException) {
                emptyList()
            }

        private companion object {
            val KEY = stringPreferencesKey("recent_topics")
        }
    }
