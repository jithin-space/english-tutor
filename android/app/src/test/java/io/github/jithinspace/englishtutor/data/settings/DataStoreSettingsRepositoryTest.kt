package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.jithinspace.englishtutor.testing.FakeTokenCipher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `stores the token only as ciphertext and reads it back`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    File(folder.root, "settings.preferences_pb")
                }
            val repository = DataStoreSettingsRepository(dataStore, FakeTokenCipher())
            assertNull(repository.serverSettings())
            assertFalse(repository.isConfigured.first())

            repository.save("https://tutor.example.org/", "secret-token")

            val stored = dataStore.data.first()[stringPreferencesKey("token_ciphertext")]
            assertEquals("enc:nekot-terces", stored)
            assertEquals(ServerSettings("https://tutor.example.org/", "secret-token"), repository.serverSettings())
            assertTrue(repository.isConfigured.first())
        }

    @Test
    fun `saving without a token keeps the saved one`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    File(folder.root, "settings.preferences_pb")
                }
            val repository = DataStoreSettingsRepository(dataStore, FakeTokenCipher())
            repository.save("https://old.example.org/", "secret-token")

            repository.save("https://new.example.org/", null)

            assertEquals(ServerSettings("https://new.example.org/", "secret-token"), repository.serverSettings())
        }

    @Test
    fun `a token that can no longer be decrypted is cleared so the learner re-enters it`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    File(folder.root, "settings.preferences_pb")
                }
            DataStoreSettingsRepository(dataStore, FakeTokenCipher()).save("https://tutor.example.org/", "secret-token")
            val keyLost =
                object : TokenCipher {
                    override fun encrypt(plaintext: String): String = error("not used")

                    override fun decrypt(ciphertext: String): String? = null
                }
            val repository = DataStoreSettingsRepository(dataStore, keyLost)

            assertNull(repository.serverSettings())
            assertFalse(repository.hasToken())
            assertFalse(repository.isConfigured.first())
            assertEquals("https://tutor.example.org/", repository.serverUrl())
        }

    @Test
    fun `settings never print the token`() {
        assertFalse(ServerSettings("https://tutor.example.org/", "secret-token").toString().contains("secret"))
    }
}
