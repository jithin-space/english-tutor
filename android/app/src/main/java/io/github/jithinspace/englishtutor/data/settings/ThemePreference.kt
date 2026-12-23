package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Which colours the app uses: the phone's own setting (the default), or always light, or always dark. */
enum class ThemeChoice(
    val wire: String,
) {
    System("system"),
    Light("light"),
    Dark("dark"),
    ;

    companion object {
        fun fromWire(value: String?): ThemeChoice = entries.find { it.wire == value } ?: System
    }
}

/** The learner's theme choice, kept on the phone. */
interface ThemePreference {
    val choice: Flow<ThemeChoice>

    suspend fun set(choice: ThemeChoice)
}

class DataStoreThemePreference
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : ThemePreference {
        override val choice: Flow<ThemeChoice> = dataStore.data.map { ThemeChoice.fromWire(it[KEY]) }

        override suspend fun set(choice: ThemeChoice) {
            dataStore.edit { it[KEY] = choice.wire }
        }

        private companion object {
            val KEY = stringPreferencesKey("theme_choice")
        }
    }
