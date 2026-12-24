package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Where the tutor server is and how to authenticate. [baseUrl] always ends with "/". */
data class ServerSettings(
    val baseUrl: String,
    val token: String,
) {
    override fun toString(): String = "ServerSettings(baseUrl=$baseUrl, token=***)"
}

interface SettingsRepository {
    val isConfigured: Flow<Boolean>

    /** Both the URL and the token, or null until both are saved. */
    suspend fun serverSettings(): ServerSettings?

    suspend fun serverUrl(): String?

    suspend fun hasToken(): Boolean

    /** The last 4 characters of the saved token, to show "ends in ..."; never the whole token. */
    suspend fun tokenHint(): String?

    /** The name the server gave this phone's person when it joined with an invite code, if any. */
    suspend fun displayName(): String?

    /** Removes the token and the name from the phone; the server address stays for the next join. */
    suspend fun clearToken()

    /** Saves the URL; a null [token] keeps the token already saved, a null [displayName] keeps the name. */
    suspend fun save(
        serverUrl: String,
        token: String?,
        displayName: String? = null,
    )
}

/** Keeps the URL in DataStore, and the token only as ciphertext from [TokenCipher]. */
class DataStoreSettingsRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
        private val cipher: TokenCipher,
    ) : SettingsRepository {
        override val isConfigured: Flow<Boolean> =
            dataStore.data.map { it[SERVER_URL] != null && it[TOKEN_CIPHERTEXT] != null }

        override suspend fun serverSettings(): ServerSettings? {
            val prefs = dataStore.data.first()
            val url = prefs[SERVER_URL] ?: return null
            val token = prefs[TOKEN_CIPHERTEXT]?.let { decryptOrForget(it) } ?: return null
            return ServerSettings(url, token)
        }

        /** If the Keystore key is gone (for example after a restore), forgets the token so it is entered again. */
        private suspend fun decryptOrForget(ciphertext: String): String? {
            val token = cipher.decrypt(ciphertext)
            if (token == null) dataStore.edit { it.remove(TOKEN_CIPHERTEXT) }
            return token
        }

        override suspend fun serverUrl(): String? = dataStore.data.first()[SERVER_URL]

        override suspend fun hasToken(): Boolean = dataStore.data.first()[TOKEN_CIPHERTEXT] != null

        override suspend fun tokenHint(): String? = dataStore.data.first()[TOKEN_HINT]

        override suspend fun clearToken() {
            dataStore.edit { prefs ->
                prefs.remove(TOKEN_CIPHERTEXT)
                prefs.remove(TOKEN_HINT)
                prefs.remove(DISPLAY_NAME)
                removeUserData(prefs)
            }
        }

        private fun removeUserData(prefs: MutablePreferences) = UserData.ALL.forEach { prefs.remove(it) }

        override suspend fun displayName(): String? = dataStore.data.first()[DISPLAY_NAME]

        override suspend fun save(
            serverUrl: String,
            token: String?,
            displayName: String?,
        ) {
            val ciphertext = token?.let(cipher::encrypt)
            dataStore.edit { prefs ->
                // A new token on a phone that already had one is another person (or another account): start clean.
                if (ciphertext != null && prefs[TOKEN_CIPHERTEXT] != null) removeUserData(prefs)
                prefs[SERVER_URL] = serverUrl
                if (ciphertext != null) {
                    prefs[TOKEN_CIPHERTEXT] = ciphertext
                    prefs[TOKEN_HINT] = token.takeLast(HINT_LENGTH)
                }
                if (displayName != null) prefs[DISPLAY_NAME] = displayName
            }
        }

        private companion object {
            val SERVER_URL = stringPreferencesKey("server_url")
            val TOKEN_CIPHERTEXT = stringPreferencesKey("token_ciphertext")
            val TOKEN_HINT = stringPreferencesKey("token_hint")
            val DISPLAY_NAME = stringPreferencesKey("display_name")
            const val HINT_LENGTH = 4
        }
    }
