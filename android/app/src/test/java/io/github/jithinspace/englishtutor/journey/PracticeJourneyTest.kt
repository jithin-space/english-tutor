package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One practice talk in the whole app (S7): Home, start, Lily's first words, the learner talks (a canned recording),
 * the learner's words and Lily's answer appear. And the learner who agreed to notice 2 on a server that now needs
 * notice 3: the first practice call answers 403 `consent_required`, the consent page opens, and agreeing saves 3.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class PracticeJourneyTest : JourneyTest() {
    /** The server's own answer for a learner who is all set up, at [consent] (the version of the notice agreed to). */
    private fun learner(consent: Int): MockResponse {
        val body =
            FakeServer
                .fixture("profile.json")
                .replace("\"consent_version\": 3", "\"consent_version\": $consent")
                .replace("\"welcomed_at\": null", "\"welcomed_at\": \"<time>\"")
        check("\"welcomed_at\": \"<time>\"" in body) { "profile.json no longer has the field this test changes" }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    private fun turnStream(): MockResponse =
        MockResponse()
            .setHeader("Content-Type", "application/x-ndjson")
            .setBody(FakeServer.fixture("turn_stream.ndjson"))

    private fun serverWith(
        consent: Int,
        onConsent: () -> Unit = {},
        startSession: () -> MockResponse,
    ) {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { learner(consent) },
                "GET /me/keeps" to { FakeServer.answer("keeps.json") },
                "POST /me/consent" to {
                    onConsent()
                    MockResponse().setResponseCode(NO_CONTENT)
                },
                "GET /stats" to { FakeServer.answer("stats.json") },
                "GET /plan" to { FakeServer.answer("opening.json") },
                "POST /sessions" to startSession,
                "POST /sessions/*/turns/stream" to ::turnStream,
            )
    }

    /**
     * The talk button answers a double-tap action (what TalkBack uses), so the test needs no finger. [described]
     * tells it from the Cancel button, which also says "Double-tap".
     */
    private fun pressTalkButton(described: String) {
        step("talk button on screen") {
            compose.onAllNodes(hasContentDescription(described, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onAllNodes(hasContentDescription(described, substring = true))
            .onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun `a learner starts a talk, speaks, and sees their words and Lily's answer`() {
        serverWith(consent = 3) { FakeServer.answer("session_started.json") }
        joinAndContinue()

        tap("Start talking")
        see("Hi Asha, I'm Lily!")

        pressTalkButton("Talk. Double-tap")
        see("Listening")
        pressTalkButton("Listening. Double-tap")

        see("I go to office")
        see("What did you talk about with your manager?")

        val seen = requests()
        assertTrue("a session was started", seen.any { it.method == "POST" && it.path == "/sessions" })
        assertTrue(
            "the recording was sent",
            seen.any {
                it.method == "POST" &&
                    it.path
                        .orEmpty()
                        .substringBefore('?')
                        .endsWith("/turns/stream")
            },
        )
    }

    @Test
    fun `a learner at notice 2 on the new server is asked to agree to notice 3 and then practises`() {
        val agreed = AtomicBoolean(false)
        serverWith(consent = 2, onConsent = { agreed.set(true) }) {
            if (agreed.get()) {
                FakeServer.answer(
                    "session_started.json",
                )
            } else {
                FakeServer.answer("consent_required.json", 403)
            }
        }
        joinAndContinue()

        tap("Start talking")
        see("What Lilibo keeps")
        tap("Keep reading")
        tapExact("I am 18 or older")
        compose.waitForIdle()
        tapExact("I agree")

        try {
            step("version 3 saved") { agreed.get() }
        } catch (error: AssertionError) {
            val seen = requests().joinToString { "${it.method} ${it.path}" }
            throw AssertionError("${error.message}\nRequests: $seen", error)
        }
        val consent = requests().single { it.method == "POST" && it.path == "/me/consent" }
        assertEquals("""{"version":3,"adult_confirmed":true}""", consent.body.readUtf8())
    }
}

private const val NO_CONTENT = 204
