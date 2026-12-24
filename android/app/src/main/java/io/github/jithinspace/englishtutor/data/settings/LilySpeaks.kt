package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * "Lily speaks" (#300): her voice outside a session, on Home, Summary, Progress and Settings. One switch for the whole
 * app, on by default (Jithin, 24 Dec); muting it once is remembered everywhere. The first-run pages keep their own
 * speaker and stay silent until it is tapped.
 */
interface LilySpeaks {
    val enabled: Flow<Boolean>

    suspend fun isEnabled(): Boolean

    suspend fun setEnabled(value: Boolean)

    /** The "Tap to mute" bubble is shown once, the first time she speaks. */
    suspend fun muteHintShown(): Boolean

    suspend fun markMuteHintShown()
}

class DataStoreLilySpeaks
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : LilySpeaks {
        override val enabled: Flow<Boolean> = dataStore.data.map { it[KEY] ?: DEFAULT_ENABLED }

        override suspend fun isEnabled(): Boolean = enabled.first()

        override suspend fun setEnabled(value: Boolean) {
            dataStore.edit { it[KEY] = value }
        }

        override suspend fun muteHintShown(): Boolean = dataStore.data.first()[HINT_KEY] ?: false

        override suspend fun markMuteHintShown() {
            dataStore.edit { it[HINT_KEY] = true }
        }

        private companion object {
            val KEY = booleanPreferencesKey("lily_speaks")
            val HINT_KEY = booleanPreferencesKey("lily_mute_hint_shown")
            const val DEFAULT_ENABLED = true
        }
    }
