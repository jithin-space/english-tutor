package io.github.jithinspace.englishtutor.journey

import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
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
}
