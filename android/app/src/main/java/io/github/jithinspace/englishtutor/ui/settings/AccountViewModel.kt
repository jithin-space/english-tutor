package io.github.jithinspace.englishtutor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.auth.AccountRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountUiState(
    val loaded: Boolean = false,
    /** The name from the invite; null for an owner phone that was set up with a pasted token. */
    val displayName: String? = null,
    val host: String? = null,
    val signingOut: Boolean = false,
    /** True once the phone is signed out; the screen then goes to Connect. */
    val signedOut: Boolean = false,
    /** False when the server could not be told: the phone is signed out here anyway. */
    val serverTold: Boolean = true,
)

/** "Signed in as ..." and Sign out in Settings (#132). Signing out works offline. */
@HiltViewModel
class AccountViewModel
    @Inject
    constructor(
        private val account: AccountRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(AccountUiState())
        val state: StateFlow<AccountUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                val name = account.displayName()
                val host = account.host()
                _state.update { it.copy(loaded = true, displayName = name, host = host) }
            }
        }

        fun signOut() {
            if (_state.value.signingOut) return
            _state.update { it.copy(signingOut = true) }
            viewModelScope.launch {
                val told = account.signOut()
                _state.update { it.copy(signingOut = false, signedOut = true, serverTold = told) }
            }
        }
    }
