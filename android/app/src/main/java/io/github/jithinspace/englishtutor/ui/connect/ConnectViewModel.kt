package io.github.jithinspace.englishtutor.ui.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.auth.IncomingInvite
import io.github.jithinspace.englishtutor.data.auth.InviteLink
import io.github.jithinspace.englishtutor.data.auth.InviteRedeemer
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.data.auth.JoinResult
import io.github.jithinspace.englishtutor.data.settings.ServerUrl
import io.github.jithinspace.englishtutor.data.settings.SettingsRepository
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
    /** A join waiting for the learner's one tap, or null. Nothing is sent to the server until it is confirmed. */
    val pending: PendingJoin? = null,
    /** Seconds left before Join works again after "too many tries"; 0 when there is no wait. */
    val cooldownSeconds: Int = 0,
    /** True when the success screen is done and the app should go to Home. */
    val done: Boolean = false,
    /** The invite that opened the app (#268), waiting on the "You're invited" page's Join tap. */
    val invite: PendingJoin? = null,
    /** True when the invite is for another server than the one this phone uses now. */
    val inviteSwitch: Boolean = false,
    /** True when the link that opened the app was not a valid invite. */
    val inviteBad: Boolean = false,
) {
    val checking: Boolean get() = status is JoinStatus.Checking
    val canJoin: Boolean get() = !checking && cooldownSeconds == 0 && address.isNotBlank() && code.isNotBlank()
}

/** The server and code the learner is about to join with, and how they got here. */
data class PendingJoin(
    /** The host as shown in "Join as a learner at ...?". */
    val host: String,
    val serverUrl: String,
    val code: String,
    /** True when the address came from a QR code, so Cancel goes back to the camera. */
    val fromScan: Boolean,
)

internal const val MAX_CODE_CHARS = 64

/**
 * The address as the field keeps it: no spaces, and no "/" at the end of a host (the invite shows the address
 * without one). A lone "https://" is left alone, so it can still be typed.
 */
internal fun cleanAddress(value: String): String {
    val text = value.trim()
    val afterScheme = if ("://" in text) text.substringAfter("://") else text
    return if (afterScheme.isEmpty()) text else text.trimEnd('/')
}

internal const val COOLDOWN_SECONDS = 300
private const val SLOW_MS = 4_000L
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
            _state.update { it.copy(address = cleanAddress(value), addressInvalid = false, status = idleAfterEdit(it)) }
        }

        fun onCodeChange(value: String) {
            // Pasting often brings a trailing newline or space. The server decides about upper and lower case.
            _state.update { it.copy(code = value.trim().take(MAX_CODE_CHARS), status = idleAfterEdit(it)) }
        }

        private fun idleAfterEdit(state: ConnectUiState): JoinStatus =
            if (state.checking) state.status else JoinStatus.Idle

        /** A valid invite QR code was read: fill both fields and ask for one tap before joining. */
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
            requestJoin(fromScan = true)
        }

        /** An invite link opened the app. Nothing is sent: the page shows the server and waits for "Join". */
        fun openInvite(incoming: IncomingInvite) {
            val link = incoming.link
            val url = link?.let { ServerUrl.normalizeForJoin(it.server) }
            val host = url?.let(ServerUrl::displayHost)
            if (link == null || url == null || host == null) {
                _state.update { it.copy(inviteBad = true, invite = null) }
                return
            }
            viewModelScope.launch {
                val saved = settings.serverUrl()?.let(ServerUrl::displayHost)
                _state.update {
                    it.copy(
                        invite = PendingJoin(host, url, link.code, fromScan = false),
                        inviteSwitch = saved != null && saved != host,
                        inviteBad = false,
                        status = JoinStatus.Idle,
                    )
                }
            }
        }

        /** "Join" on the "You're invited" page: that page is the confirmation, so no second sheet. */
        fun joinInvite() {
            val state = _state.value
            val invite = state.invite ?: return
            if (state.checking || state.cooldownSeconds > 0) return
            start(invite.serverUrl, invite.code)
        }

        fun onCameraDenied() {
            _state.update { it.copy(cameraDenied = true) }
        }

        /** The Join button: shows the host once, unless it is the server this phone already uses. */
        fun join() = requestJoin(fromScan = false)

        private fun requestJoin(fromScan: Boolean) {
            val current = _state.value
            if (!current.canJoin || current.pending != null) return
            val url = ServerUrl.normalizeForJoin(current.address)
            val host = url?.let(ServerUrl::displayHost)
            if (url == null || host == null) {
                _state.update { it.copy(addressInvalid = true) }
                return
            }
            _state.update { it.copy(addressInvalid = false) }
            viewModelScope.launch {
                val saved = settings.serverUrl()?.let(ServerUrl::displayHost)
                if (saved == host) {
                    start(url, current.code)
                } else {
                    _state.update { it.copy(pending = PendingJoin(host, url, current.code, fromScan)) }
                }
            }
        }

        /** "Join" in the confirmation. Returns nothing; the status line shows the progress. */
        fun confirmJoin() {
            val pending = _state.value.pending ?: return
            _state.update { it.copy(pending = null) }
            start(pending.serverUrl, pending.code)
        }

        /** "Cancel" in the confirmation: nothing was sent. Returns true when the learner came from the camera. */
        fun cancelJoin(): Boolean {
            val pending = _state.value.pending ?: return false
            _state.update { it.copy(pending = null) }
            return pending.fromScan
        }

        private fun start(
            url: String,
            code: String,
        ) {
            _state.update { it.copy(status = JoinStatus.Checking(), addressInvalid = false) }
            val slow =
                viewModelScope.launch {
                    delay(SLOW_MS)
                    _state.update { if (it.checking) it.copy(status = JoinStatus.Checking(slow = true)) else it }
                }
            viewModelScope.launch {
                val result = redeemer.redeem(url, code)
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
        }

        /** "Continue" on the "You're in" page. It never moves on by itself: nobody is hurried. */
        fun onContinue() {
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
