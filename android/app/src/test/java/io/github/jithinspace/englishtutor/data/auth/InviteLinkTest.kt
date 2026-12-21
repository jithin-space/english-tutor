package io.github.jithinspace.englishtutor.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteLinkTest {
    @Test
    fun `a good link gives the server address and the code`() {
        val link = parseInviteLink("englishtutor://connect?server=https%3A%2F%2Ftutor.example.org&code=ABCD-EFGH")

        assertEquals(InviteLink("https://tutor.example.org/", "ABCD-EFGH"), link)
    }

    @Test
    fun `the address may be written plainly, with a path`() {
        val link = parseInviteLink(" englishtutor://connect?server=https://tutor.example.org/api&code=x1 \n")

        assertEquals(InviteLink("https://tutor.example.org/api/", "x1"), link)
    }

    @Test
    fun `anything else is not an invite`() {
        val others =
            listOf(
                "",
                "https://tutor.example.org",
                "WIFI:S:home;T:WPA;P:secret;;",
                "englishtutor://other?server=https://tutor.example.org&code=x",
                "englishtutor://connect?server=http://tutor.example.org&code=x",
                "englishtutor://connect?server=https://tutor.example.org",
                "englishtutor://connect?server=https://tutor.example.org&code=",
                "englishtutor://connect?code=x",
                "englishtutor://connect?server=https://tutor.example.org&code=" + "x".repeat(65),
                "englishtutor://connect?server=not a url&code=x",
            )
        for (text in others) assertNull(text, parseInviteLink(text))
    }
}
