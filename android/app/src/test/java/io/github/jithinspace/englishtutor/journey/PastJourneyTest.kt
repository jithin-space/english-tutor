package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Past conversations: the bin on an opened talk asks first; "Keep it" sends nothing, "Delete talk" deletes once. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class PastJourneyTest : JourneyTest() {
    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    private fun talk(
        id: String,
        title: String,
    ) = """{"id":"$id","title":"$title","started_at":"2026-12-26T05:00:00Z","minutes":5.0,"learner_share":40}"""

    private fun serverWithTwoTalks() {
        val stats = FakeServer.fixture("stats.json").replace("\"total_sessions\": 0", "\"total_sessions\": 3")
        check("\"total_sessions\": 3" in stats) { "stats.json no longer has the field this test changes" }
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to { json(stats) },
                "GET /situations" to { json("""{"situations":[]}""") },
                "GET /opening" to { json("""{"kind":"free","suggestions":[]}""") },
                "GET /conversations" to {
                    json(
                        """{"conversations":[${talk(
                            "a1",
                            "Job talk",
                        )},${talk("b2", "Bank talk")}],"next_before":null}""",
                    )
                },
                "GET /conversations/*" to { json(talk("a1", "Job talk").dropLast(1) + ""","messages":[]}""") },
                "DELETE /conversations/*" to { MockResponse().setResponseCode(NO_CONTENT) },
            )
    }

    private fun openJobTalk() {
        see("Past conversations")
        tap("Past conversations")
        see("Job talk")
        tap("Job talk")
        see("Continue talking")
    }

    private fun tapBin() {
        step("the bin is on the opened talk") {
            compose.onAllNodes(hasContentDescription("Delete this talk")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Delete this talk").performClick()
        see("The talk and its summary will be removed. This cannot be undone.")
    }

    @Test
    fun `Keep it sends nothing, Delete talk deletes once and the list says Talk deleted`() {
        serverWithTwoTalks()
        joinAndContinue()
        openJobTalk()

        tapBin()
        tapExact("Keep it")
        step("the sheet is closed") { !compose.shows("This cannot be undone.") }
        assertTrue("nothing was deleted", requests().none { it.method == "DELETE" })

        tapBin()
        tapExact("Delete talk")
        see("Talk deleted")
        step("the row is gone") { !compose.shows("Job talk") }
        see("Bank talk")
        val deletes = requests().filter { it.method == "DELETE" }
        assertEquals(listOf("/conversations/a1"), deletes.map { it.path })
        assertFalse("no undo is offered", compose.shows("Undo"))
    }

    private companion object {
        const val NO_CONTENT = 204
    }
}
