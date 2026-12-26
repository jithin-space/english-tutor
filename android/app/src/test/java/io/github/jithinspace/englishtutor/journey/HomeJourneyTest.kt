package io.github.jithinspace.englishtutor.journey

import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Home for a learner who is all set up (S5): the greeting with the name, the plan asked for from the server and
 * "Start talking". And Home when the server cannot answer the extra questions:
 * the page and its main button must still be there.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class HomeJourneyTest : JourneyTest() {
    private fun serverWith(extra: (String) -> MockResponse) {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to { extra("stats.json") },
                "GET /opening" to { extra("opening_with_step.json") },
            )
    }

    /** The Home greeting names the learner; "You're in, Asha." on the join page must not count. */
    private fun seeGreeting() =
        step("the Home greeting") {
            Regex("(Good (morning|afternoon|evening)|Hello|Hi), Asha").containsMatchIn(compose.screenText())
        }

    @Test
    fun `Home greets the learner by name and offers the plan and Start talking`() {
        serverWith { FakeServer.answer(it) }
        joinAndContinue()

        see("Start talking")
        seeGreeting()
        assertTrue("the plan was asked for", requests().any { it.path == "/opening" })
    }

    @Test
    fun `Home still shows the greeting and Start talking when the server answers 503 to the extras`() {
        serverWith { FakeServer.answer("error_503.json", 503) }
        joinAndContinue()

        see("Start talking")
        seeGreeting()
    }

    /** Home with three ideas from GET /opening (the first is the card) and a session that can start. */
    private fun serverWithIdeas() {
        val ideas =
            """{"kind":"free","suggestions":[
                |{"id":"s1","title":"Past tense","why":"A mistake that keeps coming back","icon":"clock"},
                |{"id":"s2","title":"Job interview","why":"Your goal","icon":"brief"},
                |{"id":"s3","title":"Ordering coffee","why":"An easy warm-up","icon":"coffee"}]}
            """.trimMargin()
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to { FakeServer.answer("stats.json") },
                "GET /opening" to { MockResponse().setHeader("Content-Type", "application/json").setBody(ideas) },
                "POST /sessions" to { FakeServer.answer("session_started.json") },
            )
    }

    @Test
    fun `the length on the card opens a window, and Start talking sends the length chosen there`() {
        serverWithIdeas()
        joinAndContinue()

        see("Past tense")
        tap("5 minutes")
        see("How long?")
        tapExact("15 min")
        tap("Start talking")
        see("Hi Asha, I'm Lily!")

        val started = requests().first { it.method == "POST" && it.path == "/sessions" }
        assertTrue(started.body.readUtf8().contains(""""minutes":15"""))
    }

    @Test
    fun `Other ideas opens its window, picking one puts it on the card and starts nothing`() {
        serverWithIdeas()
        joinAndContinue()

        see("Start talking")
        tap("Other ideas")
        see("Job interview")
        tap("Job interview")

        step("the window is closed") { !compose.shows("MORE IDEAS") }
        see("Job interview")
        assertTrue("no session was started", requests().none { it.method == "POST" && it.path == "/sessions" })
    }

    @Test
    fun `a new learner has no MORE rows with nothing behind them`() {
        serverWith { FakeServer.answer(it) }
        joinAndContinue()

        see("Start talking")
        assertFalse(compose.shows("MORE"))
        assertFalse(compose.shows("Other ideas"))
        assertFalse(compose.shows("Three words for today"))
        assertFalse(compose.shows("Past conversations"))
    }
}
