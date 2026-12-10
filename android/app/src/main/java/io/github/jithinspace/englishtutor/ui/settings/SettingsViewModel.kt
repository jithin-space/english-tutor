package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.settings.ServerUrl
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val loading: Boolean = true,
    val serverUrl: String = "",
    /** What the learner typed; the saved token is never read back into the UI. */
    val tokenInput: String = "",
    val hasSavedToken: Boolean = false,
    val urlInvalid: Boolean = false,
    val tokenMissing: Boolean = false,
    val saved: Boolean = false,
)

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SettingsUiState())
        val state: StateFlow<SettingsUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val url = settings.serverUrl().orEmpty()
                val hasToken = settings.hasToken()
                _state.update { it.copy(loading = false, serverUrl = url, hasSavedToken = hasToken) }
            }
        }

        fun onServerUrlChange(value: String) {
            _state.update { it.copy(serverUrl = value, urlInvalid = false, saved = false) }
        }

        fun onTokenChange(value: String) {
            _state.update { it.copy(tokenInput = value, tokenMissing = false, saved = false) }
        }

        fun save() {
            val current = _state.value
            val url = ServerUrl.normalize(current.serverUrl)
            val token = current.tokenInput.trim().ifEmpty { null }
            val tokenMissing = token == null && !current.hasSavedToken
            if (url == null || tokenMissing) {
                _state.update { it.copy(urlInvalid = url == null, tokenMissing = tokenMissing) }
                return
            }
            viewModelScope.launch {
                settings.save(url, token)
                _state.update {
                    it.copy(serverUrl = url, tokenInput = "", hasSavedToken = true, saved = true)
                }
            }
        }
    }
