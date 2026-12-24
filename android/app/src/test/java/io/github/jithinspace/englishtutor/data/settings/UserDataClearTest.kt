package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.jithinspace.englishtutor.testing.FakeTokenCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private typealias UserStore = androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>

class UserDataClearTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val theme = stringPreferencesKey("theme")

    private fun TestScope.store() =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "settings.preferences_pb") }

    private suspend fun UserStore.fill() {
        edit { prefs ->
            prefs[UserData.FOCUS_AREAS] = "[]"
            prefs[UserData.SESSION_MINUTES] = 20
            prefs[UserData.RECENT_TOPICS] = "[\"Travel\"]"
            prefs[UserData.FEEDBACK_QUEUE] = "[]"
            prefs[theme] = "dark"
        }
    }

    private suspend fun UserStore.userValues() = data.first().let { prefs -> UserData.ALL.map { prefs[it] } }

    @Test
    fun `sign-out removes the per-person values and keeps device settings`() =
        runTest {
            val dataStore = store()
            val settings = DataStoreSettingsRepository(dataStore, FakeTokenCipher())
            settings.save("https://tutor.example.org/", "token-1", "Meera")
            dataStore.fill()

            settings.clearToken()

            assertEquals(UserData.ALL.map { null }, dataStore.userValues())
            assertEquals("dark", dataStore.data.first()[theme])
            assertNotNull(settings.serverUrl())
        }

    @Test
    fun `joining as someone else removes the previous person's values`() =
        runTest {
            val dataStore = store()
            val settings = DataStoreSettingsRepository(dataStore, FakeTokenCipher())
            settings.save("https://tutor.example.org/", "token-1", "Meera")
            dataStore.fill()

            settings.save("https://tutor.example.org/", "token-2", "Ravi")

            assertEquals(UserData.ALL.map { null }, dataStore.userValues())
            assertEquals("dark", dataStore.data.first()[theme])
            assertEquals("Ravi", settings.displayName())
        }

    @Test
    fun `the first join and a save without a token keep what is there`() =
        runTest {
            val dataStore = store()
            val settings = DataStoreSettingsRepository(dataStore, FakeTokenCipher())
            dataStore.fill()

            settings.save("https://tutor.example.org/", "token-1", "Meera")
            assertEquals(20, dataStore.data.first()[UserData.SESSION_MINUTES])

            settings.save("https://other.example.org/", null)
            assertEquals(20, dataStore.data.first()[UserData.SESSION_MINUTES])
        }
}
