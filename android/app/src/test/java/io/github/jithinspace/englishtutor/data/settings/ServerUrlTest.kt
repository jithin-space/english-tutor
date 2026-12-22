package io.github.jithinspace.englishtutor.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerUrlTest {
    @Test
    fun `adds a trailing slash so Retrofit can resolve paths`() {
        assertEquals("https://tutor.example.org/", ServerUrl.normalize("https://tutor.example.org"))
        assertEquals("https://example.org/tutor/", ServerUrl.normalize("  https://example.org/tutor "))
        assertEquals("https://example.org/tutor/", ServerUrl.normalize("https://example.org/tutor/"))
    }

    @Test
    fun `refuses plain HTTP and text that is not a URL`() {
        assertNull(ServerUrl.normalize("http://tutor.example.org"))
        assertNull(ServerUrl.normalize("tutor.example.org"))
        assertNull(ServerUrl.normalize(""))
    }

    @Test
    fun `join refuses a user name or password in the address`() {
        assertNull(ServerUrl.normalizeForJoin("https://tutor.example.org@evil.example.net"))
        assertNull(ServerUrl.normalizeForJoin("https://user:pw@tutor.example.org"))
        assertEquals("https://tutor.example.org/", ServerUrl.normalizeForJoin("https://tutor.example.org"))
    }

    @Test
    fun `the shown host keeps punycode and a non-standard port`() {
        assertEquals("tutor.example.org", ServerUrl.displayHost("https://tutor.example.org/"))
        assertEquals("xn--tutr-bra.example.org:8443", ServerUrl.displayHost("https://xn--tutr-bra.example.org:8443/"))
        val long = "a".repeat(60) + ".example.org"
        assertEquals(long, ServerUrl.displayHost("https://$long/"))
        assertNull(ServerUrl.displayHost("not a url"))
    }
}
