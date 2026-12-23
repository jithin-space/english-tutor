package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Whether to show "or tap once to start" under the talk button. It is shown in the first [SESSIONS_WITH_HINT]
 * sessions only, so a learner who holds the button never has to read it again.
 */
interface TapHint {
    /** Counts one more session and says whether this one shows the hint. */
    suspend fun sessionStarted(): Boolean

    companion object {
        const val SESSIONS_WITH_HINT = 3
    }
}

class DataStoreTapHint
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : TapHint {
        override suspend fun sessionStarted(): Boolean {
            val seen = dataStore.data.first()[KEY] ?: 0
            if (seen < TapHint.SESSIONS_WITH_HINT) dataStore.edit { it[KEY] = seen + 1 }
            return seen < TapHint.SESSIONS_WITH_HINT
        }

        private companion object {
            val KEY = intPreferencesKey("tap_hint_sessions")
        }
    }
