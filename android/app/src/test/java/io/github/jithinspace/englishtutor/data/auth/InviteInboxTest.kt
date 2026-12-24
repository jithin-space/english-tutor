package io.github.jithinspace.englishtutor.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteInboxTest {
    private val inbox = InviteInbox()

    @Test
    fun `a valid link is held until it is taken, once`() {
        inbox.offer("englishtutor://connect?server=https%3A%2F%2Ftutor.example.org&code=ABCD-EFGH")

        val taken = inbox.take()

        assertEquals("ABCD-EFGH", taken?.link?.code)
        assertEquals("https://tutor.example.org/", taken?.link?.server)
        assertNull(inbox.take())
    }

    @Test
    fun `a broken invite link is kept as not valid`() {
        inbox.offer("englishtutor://connect?server=http%3A%2F%2Ftutor.example.org&code=ABCD")

        val taken = inbox.take()

        assertNull(taken?.link)
        assertEquals(IncomingInvite(null), taken)
    }

    @Test
    fun `other addresses are ignored`() {
        inbox.offer("https://tutor.example.org/join#code=ABCD")
        inbox.offer(null)

        assertNull(inbox.take())
    }
}
