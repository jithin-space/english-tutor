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

/** The "What shall we talk about?" list on Home: one tap chooses and closes, Home shows it, Start talking starts it. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class HomeTopicListTest : JourneyTest() {
    private fun serverWithIdeas() {
        val ideas =
            """{"kind":"free","suggestions":[
                |{"id":"s1","title":"Past tense","why":"A mistake that keeps coming back","icon":"clock"}]}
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
    fun `Surprise me closes the list at one tap, Home says so, and Start talking asks for a random topic`() {
        serverWithIdeas()
        joinAndContinue()

        see("Past tense")
        tap("Change")
        see("What shall we talk about?")
        see("Talk about anything")
        see("A random topic from")
        tap("Surprise me")

        step("the list is closed") { !compose.shows("What shall we talk about?") }
        see("You chose")
        see("A surprise topic from")
        assertFalse("nothing started yet", requests().any { it.method == "POST" && it.path == "/sessions" })

        tap("Start talking")
        see("Hi Asha, I'm Lily!")
        val started = requests().first { it.method == "POST" && it.path == "/sessions" }
        assertTrue(started.body.readUtf8().contains(""""topic_mode":"random""""))
    }
}
