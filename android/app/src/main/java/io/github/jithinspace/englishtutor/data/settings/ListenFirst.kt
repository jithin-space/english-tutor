package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * "Listen first" (#256): in a talk, Lily's newest words stay hidden while she speaks until the learner taps "Show
 * words". Off by default: the text stays in step with her voice. With TalkBack on it is ignored.
 */
interface ListenFirst {
    val enabled: Flow<Boolean>

    suspend fun setEnabled(value: Boolean)
}

class DataStoreListenFirst
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : ListenFirst {
        override val enabled: Flow<Boolean> = dataStore.data.map { it[KEY] ?: false }

        override suspend fun setEnabled(value: Boolean) {
            dataStore.edit { it[KEY] = value }
        }

        private companion object {
            val KEY = booleanPreferencesKey("listen_first")
        }
    }
