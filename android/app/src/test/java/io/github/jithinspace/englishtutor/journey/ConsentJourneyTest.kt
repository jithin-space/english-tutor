package io.github.jithinspace.englishtutor.journey

import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * The consent page (notice 3, #421) in the whole app: join, then agree. The words come from the real `keeps.json`
 * the server's own tests saved. What is saved is the version of the words that were on the screen.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class ConsentJourneyTest : JourneyTest() {
    /** The server's own answer for a learner who has not agreed yet (`profile.json` with the consent taken out). */
    private fun newLearner(): MockResponse {
        val body =
            FakeServer
                .fixture("profile.json")
                .replace("\"consent_version\": 3", "\"consent_version\": null")
                .replace("\"consent_at\": \"<time>\"", "\"consent_at\": null")
        check("\"consent_version\": null" in body) { "profile.json no longer has the field this test changes" }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    private fun serverWith(keeps: () -> MockResponse) {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to ::newLearner,
                "GET /me/keeps" to keeps,
                "POST /me/consent" to { MockResponse().setResponseCode(NO_CONTENT) },
            )
    }

    /** Every request the app made so far, in order. */
    private fun requests(): List<RecordedRequest> =
        generateSequence { server.takeRequest(QUIET_MILLIS, TimeUnit.MILLISECONDS) }.toList()

    @Test
    fun `agreeing to notice 3 saves version 3 and moves on to the welcome questions`() {
        serverWith { FakeServer.answer("keeps.json") }
        joinAndContinue()

        see("What Lilibo keeps")
        see("Your voice")
        see("Keep reading")
        check(!compose.shows("I agree to") && compose.shows("appears at the end")) { "I agree came before the end" }
        tap("Keep reading")
        tapExact("I am 18 or older")
        tapExact("I agree")

        see("What should we call you?")
        val consent = requests().single { it.method == "POST" && it.path == "/me/consent" }
        assertEquals("""{"version":3,"adult_confirmed":true}""", consent.body.readUtf8())
    }

    @Test
    fun `an older server without the page gets the old page and saves version 2`() {
        serverWith { MockResponse().setResponseCode(NOT_FOUND) }
        joinAndContinue()

        see("How Lilibo uses your data")
        tapExact("I am 18 or older")
        tapExact("I agree to this")
        tapExact("Continue")

        see("What should we call you?")
        val consent = requests().single { it.method == "POST" && it.path == "/me/consent" }
        assertEquals("""{"version":2,"adult_confirmed":true}""", consent.body.readUtf8())
    }

    @Test
    fun `words that cannot be loaded say so and save nothing`() {
        serverWith { MockResponse().setResponseCode(SERVER_ERROR) }
        joinAndContinue()

        see("Could not load this page")
        assertTrue("nothing can be agreed to", !compose.shows("I agree"))
        assertTrue("nothing was saved", requests().none { it.method == "POST" && it.path == "/me/consent" })
    }
}

private const val NO_CONTENT = 204
private const val NOT_FOUND = 404
private const val SERVER_ERROR = 500
private const val QUIET_MILLIS = 200L
