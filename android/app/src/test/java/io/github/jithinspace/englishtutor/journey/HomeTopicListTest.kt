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
    private fun serverWithIdeas(talked: Boolean = false) {
        val ideas =
            """{"kind":"free","suggestions":[
                |{"id":"s1","title":"Past tense","why":"A mistake that keeps coming back","icon":"clock"}]}
            """.trimMargin()
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to { if (talked) afterThreeTalks() else FakeServer.answer("stats.json") },
                "GET /situations" to {
                    MockResponse().setHeader("Content-Type", "application/json").setBody(
                        """{"situations":[
                            |{"id":"job-interview","title":"Job interview","line":"Answer questions about your work.","icon":"interview"},
                            |{"id":"bank-call","title":"Calling the bank","line":"Sort out a card problem.","icon":"bank"}]}
                        """.trimMargin(),
                    )
                },
                "GET /opening" to { MockResponse().setHeader("Content-Type", "application/json").setBody(ideas) },
                "POST /sessions" to { FakeServer.answer("session_started.json") },
            )
    }

    private fun afterThreeTalks(): MockResponse {
        val body = FakeServer.fixture("stats.json").replace("\"total_sessions\": 0", "\"total_sessions\": 3")
        check("\"total_sessions\": 3" in body) { "stats.json no longer has the field this test changes" }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    @Test
    fun `a situation row ticks, closes the list, and Home shows it as the choice`() {
        serverWithIdeas(talked = true)
        joinAndContinue()

        see("Past tense")
        tap("Change")
        see("PLAYS THE OTHER PERSON")
        tap("Calling the bank")

        step("the list is closed") { !compose.shows("What shall we talk about?") }
        see("YOU CHOSE")
        see("Sort out a card problem.")
        assertFalse("nothing started yet", requests().any { it.method == "POST" && it.path == "/sessions" })
    }

    @Test
    fun `Talk about anything opens its own field instead of closing the list`() {
        serverWithIdeas()
        joinAndContinue()

        see("Past tense")
        tap("Change")
        tap("Talk about anything")

        see("Use this topic")
        see("Your topic")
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
        see("YOU CHOSE")
        see("A surprise topic from")
        assertFalse("nothing started yet", requests().any { it.method == "POST" && it.path == "/sessions" })

        tap("Start talking")
        see("Hi Asha, I'm Lily!")
        val started = requests().first { it.method == "POST" && it.path == "/sessions" }
        assertTrue(started.body.readUtf8().contains(""""topic_mode":"random""""))
    }
}
