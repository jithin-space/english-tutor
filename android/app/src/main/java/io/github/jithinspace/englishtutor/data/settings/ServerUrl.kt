package io.github.jithinspace.englishtutor.data.settings

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object ServerUrl {
    /**
     * Returns the URL as a Retrofit base URL (ending in "/"), or null if it is not a valid HTTPS URL.
     * Plain HTTP is refused because the token travels with every request.
     */
    fun normalize(input: String): String? {
        val url = input.trim().toHttpUrlOrNull() ?: return null
        if (!url.isHttps) return null
        val text = url.toString()
        return if (text.endsWith("/")) text else "$text/"
    }

    /**
     * Like [normalize], but also refuses an address with a user name or password in it
     * (`https://user:pass@host`), which can make a server look like another one.
     */
    fun normalizeForJoin(input: String): String? {
        val text = normalize(input) ?: return null
        val url = text.toHttpUrlOrNull() ?: return null
        return text.takeIf { url.username.isEmpty() && url.password.isEmpty() }
    }

    /**
     * The host to show in "Join as a learner at ...?": in full, as written in the address (a punycode name stays
     * `xn--...`), with the port when it is not the usual 443.
     */
    fun displayHost(normalized: String): String? {
        val url = normalized.toHttpUrlOrNull() ?: return null
        return if (url.port == HTTPS_PORT) url.host else "${url.host}:${url.port}"
    }

    private const val HTTPS_PORT = 443
}
