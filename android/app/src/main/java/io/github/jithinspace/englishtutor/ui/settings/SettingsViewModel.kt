package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.ConnectionChecker
import io.github.jithinspace.englishtutor.data.ConnectionResult
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.data.settings.ServerUrl
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the connection test stands; shown as a banner above the Save button. */
sealed interface ConnectionStatus {
    data object Idle : ConnectionStatus

    data object Testing : ConnectionStatus

    /** The test passed; [saved] is false for "Test only". */
    data class Connected(
        val saved: Boolean,
    ) : ConnectionStatus

    data class Failed(
        val result: ConnectionResult,
    ) : ConnectionStatus
}

data class SettingsUiState(
    val loading: Boolean = true,
    val serverUrl: String = "",
    /** What the learner typed; the saved token is never read back into the UI. */
    val tokenInput: String = "",
    val tokenVisible: Boolean = false,
    val hasSavedToken: Boolean = false,
    /** Last 4 characters of the saved token, for "Saved, ends in ...". */
    val tokenHint: String? = null,
    val urlInvalid: Boolean = false,
    val tokenMissing: Boolean = false,
    val status: ConnectionStatus = ConnectionStatus.Idle,
    /** True once the success message has been shown; the screen then leaves Settings. */
    val saved: Boolean = false,
) {
    val testing: Boolean get() = status == ConnectionStatus.Testing
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val checker: ConnectionChecker,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SettingsUiState())
        val state: StateFlow<SettingsUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val url = settings.serverUrl().orEmpty()
                val hasToken = settings.hasToken()
                val hint = settings.tokenHint()
                _state.update {
                    it.copy(loading = false, serverUrl = url, hasSavedToken = hasToken, tokenHint = hint)
                }
            }
        }

        fun onServerUrlChange(value: String) {
            _state.update { it.copy(serverUrl = value, urlInvalid = false, status = ConnectionStatus.Idle) }
        }

        fun onTokenChange(value: String) {
            // Pasting often brings a trailing newline, which would look like a wrong token.
            _state.update { it.copy(tokenInput = value.trim(), tokenMissing = false, status = ConnectionStatus.Idle) }
        }

        fun toggleTokenVisible() {
            _state.update { it.copy(tokenVisible = !it.tokenVisible) }
        }

        /** Tests the connection and saves only if it works. */
        fun save() = run(saveOnSuccess = true)

        /** Tests the connection without saving. */
        fun testOnly() = run(saveOnSuccess = false)

        private fun run(saveOnSuccess: Boolean) {
            val current = _state.value
            if (current.status == ConnectionStatus.Testing) return
            val url = ServerUrl.normalize(current.serverUrl)
            val typed = current.tokenInput.trim().ifEmpty { null }
            val tokenMissing = typed == null && !current.hasSavedToken
            if (url == null || tokenMissing) {
                _state.update { it.copy(urlInvalid = url == null, tokenMissing = tokenMissing) }
                return
            }
            _state.update { it.copy(status = ConnectionStatus.Testing) }
            viewModelScope.launch {
                val token = typed ?: settings.serverSettings()?.token
                val result =
                    if (token == null) {
                        ConnectionResult.WrongToken
                    } else {
                        checker.check(ServerSettings(url, token))
                    }
                if (result != ConnectionResult.Connected) {
                    _state.update { it.copy(status = ConnectionStatus.Failed(result)) }
                } else if (saveOnSuccess) {
                    settings.save(url, typed)
                    _state.update {
                        it.copy(
                            serverUrl = url,
                            tokenInput = "",
                            tokenVisible = false,
                            hasSavedToken = true,
                            tokenHint = settings.tokenHint(),
                            status = ConnectionStatus.Connected(saved = true),
                        )
                    }
                    delay(SUCCESS_SHOWN_MS)
                    _state.update { it.copy(saved = true) }
                } else {
                    _state.update { it.copy(status = ConnectionStatus.Connected(saved = false)) }
                }
            }
        }

        /** Called after the screen has left Settings, so coming back does not leave again. */
        fun onLeft() {
            _state.update { it.copy(saved = false, status = ConnectionStatus.Idle) }
        }

        private companion object {
            const val SUCCESS_SHOWN_MS = 800L
        }
    }
