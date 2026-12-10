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
}
