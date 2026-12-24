package io.github.jithinspace.englishtutor.data.summary

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import io.github.jithinspace.englishtutor.data.settings.UserData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** A talk whose summary was not ready when the learner left the Preparing page: Progress asks for it later. */
data class WaitingSummary(
    val sessionId: String,
    val minutes: Int,
)

interface LateSummary {
    val waiting: Flow<WaitingSummary?>

    suspend fun keepWaiting(summary: WaitingSummary)

    suspend fun clear()
}

class DataStoreLateSummary
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : LateSummary {
        override val waiting: Flow<WaitingSummary?> = dataStore.data.map { it[KEY]?.let(::decode) }

        override suspend fun keepWaiting(summary: WaitingSummary) {
            dataStore.edit { it[KEY] = "${summary.minutes}$SEPARATOR${summary.sessionId}" }
        }

        override suspend fun clear() {
            dataStore.edit { it.remove(KEY) }
        }

        private fun decode(text: String): WaitingSummary? {
            val minutes = text.substringBefore(SEPARATOR).toIntOrNull() ?: return null
            val id = text.substringAfter(SEPARATOR, "").takeIf { it.isNotBlank() } ?: return null
            return WaitingSummary(id, minutes)
        }

        private companion object {
            val KEY = UserData.LATE_SUMMARY
            const val SEPARATOR = ":"
        }
    }
