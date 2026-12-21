package io.github.jithinspace.englishtutor.ui.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.auth.InviteLink
import io.github.jithinspace.englishtutor.data.auth.InviteRedeemer
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.data.auth.JoinResult
import io.github.jithinspace.englishtutor.data.settings.ServerUrl
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface JoinStatus {
    data object Idle : JoinStatus

    /** The code is being checked; [slow] after a few seconds, so the learner knows it is still working. */
    data class Checking(
        val slow: Boolean = false,
    ) : JoinStatus

    data class Joined(
        val displayName: String?,
        val tutorName: String?,
    ) : JoinStatus

    data class Failed(
        val problem: JoinProblem,
    ) : JoinStatus
}

data class ConnectUiState(
    val address: String = "",
    val code: String = "",
    val addressInvalid: Boolean = false,
    /** True after the camera permission was refused: the page says so and offers the typed way. */
    val cameraDenied: Boolean = false,
    val status: JoinStatus = JoinStatus.Idle,
    /** Seconds left before Join works again after "too many tries"; 0 when there is no wait. */
    val cooldownSeconds: Int = 0,
    /** True when the success screen is done and the app should go to Home. */
    val done: Boolean = false,
) {
    val checking: Boolean get() = status is JoinStatus.Checking
    val canJoin: Boolean get() = !checking && cooldownSeconds == 0 && address.isNotBlank() && code.isNotBlank()
}

internal const val MAX_CODE_CHARS = 64
internal const val COOLDOWN_SECONDS = 300
private const val SLOW_MS = 4_000L
private const val SUCCESS_MS = 1_200L
private const val SECOND_MS = 1_000L

/** Joining with an invite code (#132): the server address and the code are typed, or come from a QR code. */
@HiltViewModel
class ConnectViewModel
    @Inject
    constructor(
        private val redeemer: InviteRedeemer,
        private val settings: SettingsRepository,
        private val authState: AuthState,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ConnectUiState())
        val state: StateFlow<ConnectUiState> = _state.asStateFlow()
        private var finishJob: Job? = null

        /** True when the server refused this phone's token: the page then explains that the learner was signed out. */
        val signedOutNotice: StateFlow<Boolean> = authState.signedOutNotice

        init {
            // After a sign-out or a revoked token, the address of the last server is still there.
            viewModelScope.launch {
                val last = settings.serverUrl().orEmpty()
                _state.update { if (it.address.isEmpty()) it.copy(address = last) else it }
            }
        }

        fun onAddressChange(value: String) {
            _state.update { it.copy(address = value, addressInvalid = false, status = idleAfterEdit(it)) }
        }

        fun onCodeChange(value: String) {
            // Pasting often brings a trailing newline or space. The server decides about upper and lower case.
            _state.update { it.copy(code = value.trim().take(MAX_CODE_CHARS), status = idleAfterEdit(it)) }
        }

        private fun idleAfterEdit(state: ConnectUiState): JoinStatus =
            if (state.checking) state.status else JoinStatus.Idle

        /** A valid invite QR code was read: fill both fields and join straight away. */
        fun onScanned(link: InviteLink) {
            _state.update {
                it.copy(
                    address = link.server,
                    code = link.code,
                    addressInvalid = false,
                    cameraDenied = false,
                    status = JoinStatus.Idle,
                )
            }
            join()
        }

        fun onCameraDenied() {
            _state.update { it.copy(cameraDenied = true) }
        }

        fun join() {
            val current = _state.value
            if (!current.canJoin) return
            val url = ServerUrl.normalize(current.address)
            if (url == null) {
                _state.update { it.copy(addressInvalid = true) }
                return
            }
            _state.update { it.copy(status = JoinStatus.Checking(), addressInvalid = false) }
            val slow =
                viewModelScope.launch {
                    delay(SLOW_MS)
                    _state.update { if (it.checking) it.copy(status = JoinStatus.Checking(slow = true)) else it }
                }
            viewModelScope.launch {
                val result = redeemer.redeem(url, current.code)
                slow.cancel()
                when (result) {
                    is JoinResult.Joined -> succeed(result)
                    is JoinResult.Failed -> fail(result.problem)
                }
            }
        }

        private fun succeed(result: JoinResult.Joined) {
            authState.clearNotice()
            _state.update { it.copy(status = JoinStatus.Joined(result.displayName, result.tutorName), code = "") }
            finishJob =
                viewModelScope.launch {
                    delay(SUCCESS_MS)
                    onContinue()
                }
        }

        /** "Tap to continue" on the success screen, or the end of its 1.2 seconds. */
        fun onContinue() {
            finishJob?.cancel()
            _state.update { it.copy(done = true) }
        }

        private fun fail(problem: JoinProblem) {
            _state.update { it.copy(status = JoinStatus.Failed(problem)) }
            if (problem == JoinProblem.TooManyTries) startCooldown()
        }

        private fun startCooldown() {
            _state.update { it.copy(cooldownSeconds = COOLDOWN_SECONDS) }
            viewModelScope.launch {
                while (_state.value.cooldownSeconds > 0) {
                    delay(SECOND_MS)
                    _state.update { it.copy(cooldownSeconds = (it.cooldownSeconds - 1).coerceAtLeast(0)) }
                }
            }
        }
    }
