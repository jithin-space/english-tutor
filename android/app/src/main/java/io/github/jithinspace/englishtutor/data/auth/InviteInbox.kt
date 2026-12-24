package io.github.jithinspace.englishtutor.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** An invite link that opened the app. [link] is null when it was not a valid invite. */
data class IncomingInvite(
    val link: InviteLink?,
)

/**
 * Holds the invite link that opened the app until the "You're invited" page has taken it (#268). The link is
 * untrusted data from another app: it is only parsed here, and nothing is sent anywhere.
 */
@Singleton
class InviteInbox
    @Inject
    constructor() {
        private val _incoming = MutableStateFlow<IncomingInvite?>(null)
        val incoming: StateFlow<IncomingInvite?> = _incoming.asStateFlow()

        /** [data] is the address of a VIEW intent. Anything that is not an `englishtutor:` link is ignored. */
        fun offer(data: String?) {
            if (data == null || !data.startsWith("$SCHEME:", ignoreCase = true)) return
            _incoming.value = IncomingInvite(parseInviteLink(data))
        }

        /** The page takes the link once; it is gone from here after that. */
        fun take(): IncomingInvite? = _incoming.value.also { _incoming.value = null }
    }

private const val SCHEME = "englishtutor"
