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
 * "Faster replies" (ADR 0005, phase 2): the server starts speaking while the tutor is still writing. It is off until
 * it has been measured on the laptop, and the learner can switch it on in Settings.
 */
interface EarlyReplies {
    val enabled: Flow<Boolean>

    suspend fun isEnabled(): Boolean

    suspend fun setEnabled(value: Boolean)
}

class DataStoreEarlyReplies
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : EarlyReplies {
        override val enabled: Flow<Boolean> = dataStore.data.map { it[KEY] ?: false }

        override suspend fun isEnabled(): Boolean = enabled.first()

        override suspend fun setEnabled(value: Boolean) {
            dataStore.edit { it[KEY] = value }
        }

        private companion object {
            val KEY = booleanPreferencesKey("early_replies")
        }
    }
