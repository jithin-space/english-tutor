package io.github.jithinspace.englishtutor.data.auth

import io.github.jithinspace.englishtutor.data.settings.ServerUrl
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder

/** What an invite QR code carries: the server's address and the one-time code. */
data class InviteLink(
    val server: String,
    val code: String,
)

private const val SCHEME = "englishtutor"
private const val HOST = "connect"
private const val MAX_CODE = 64

/**
 * Reads `englishtutor://connect?server=<https address>&code=<code>`, or null for anything else (another kind of QR
 * code, an http address, a missing code). It comes from the scanner or, since #268, from the invite page. Either way
 * it is untrusted: the app shows the server and joins only after the learner's tap.
 */
fun parseInviteLink(text: String): InviteLink? {
    val uri =
        try {
            URI(text.trim())
        } catch (_: URISyntaxException) {
            null
        }
    val values = if (uri?.scheme == SCHEME && uri.host == HOST) queryOf(uri) else emptyMap()
    val server = values["server"]?.let(ServerUrl::normalize)
    val code = values["code"]?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_CODE }
    return if (server != null && code != null) InviteLink(server, code) else null
}

private fun queryOf(uri: URI): Map<String, String> =
    try {
        uri.rawQuery
            .orEmpty()
            .split('&')
            .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 } }
            .associate { (key, value) -> key to URLDecoder.decode(value, "UTF-8") }
    } catch (_: IllegalArgumentException) {
        emptyMap() // a broken %-escape
    }
