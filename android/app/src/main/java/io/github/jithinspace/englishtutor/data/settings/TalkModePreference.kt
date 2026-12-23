package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** How the talk button is used: tap to start and tap to send, hold and release, or either (the default). */
enum class TalkMode(
    val wire: String,
) {
    Both("both"),
    Tap("tap"),
    Hold("hold"),
    ;

    companion object {
        fun fromWire(value: String?): TalkMode = entries.find { it.wire == value } ?: Both
    }
}

/** The learner's talk button choice, kept on the phone. */
interface TalkModePreference {
    val mode: Flow<TalkMode>

    suspend fun set(mode: TalkMode)
}

class DataStoreTalkModePreference
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : TalkModePreference {
        override val mode: Flow<TalkMode> = dataStore.data.map { TalkMode.fromWire(it[KEY]) }

        override suspend fun set(mode: TalkMode) {
            dataStore.edit { it[KEY] = mode.wire }
        }

        private companion object {
            val KEY = stringPreferencesKey("talk_mode")
        }
    }
