package io.github.jithinspace.englishtutor.journey

import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S1 of the journey design (docs/e2e.md): joining by typing the address and the invite code. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class JoinJourneyTest : JourneyTest() {
    @Test
    fun `typing a good address and code joins and greets by name`() {
        server.enqueue(FakeServer.answer("join.json"))
        typeInvite(code = "TESTCODE")

        see("Join this tutor?")
        step("the sheet shows the address in full") { compose.shows("localhost:${server.port}") }
        pressJoinInSheet()

        see("You're in, Asha.")
        val request = server.takeRequest()
        check(request.path?.contains("redeem") == true) { "Asked the wrong place: ${request.path}" }
    }

    @Test
    fun `a wrong code says so in plain words`() {
        // The real answer for a code that does not work (the server answers 404, code "invite_invalid").
        server.enqueue(FakeServer.answer("join_used_again.json", status = 404))
        typeInvite(code = "WRONG")
        see("Join this tutor?")
        pressJoinInSheet()

        see("That code is not right")
    }
}
