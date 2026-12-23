package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** How long the learner wants a session to be, in minutes. The server lists the lengths it offers in GET /me. */
interface SessionLength {
    val selected: Flow<Int>

    suspend fun current(): Int

    suspend fun set(minutes: Int)

    companion object {
        /** What a learner who has not chosen gets. */
        const val DEFAULT_MINUTES = 10
    }
}

class DataStoreSessionLength
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : SessionLength {
        override val selected: Flow<Int> = dataStore.data.map { it[KEY] ?: SessionLength.DEFAULT_MINUTES }

        override suspend fun current(): Int = selected.first()

        override suspend fun set(minutes: Int) {
            dataStore.edit { it[KEY] = minutes }
        }

        private companion object {
            val KEY = intPreferencesKey("session_minutes")
        }
    }
