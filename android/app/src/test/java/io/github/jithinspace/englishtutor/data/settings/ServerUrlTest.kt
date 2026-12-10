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
}
