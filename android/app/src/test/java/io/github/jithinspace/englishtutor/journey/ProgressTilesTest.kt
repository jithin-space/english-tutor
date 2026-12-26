package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.test.hasContentDescription
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The three picture tiles on Progress read out their numbers, and a first week says "First talk". */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class ProgressTilesTest : JourneyTest() {
    private fun statsWithTiles(): MockResponse {
        val stats = JSONObject(FakeServer.fixture("stats.json"))
        stats.put("total_sessions", 3)
        val progress = stats.getJSONObject("progress")
        progress.getJSONObject("talking_share").put("value", 42.0)
        progress.getJSONObject("words_per_answer").put("value", 12.0)
        progress.put("starting_point", JSONObject("""{"since":"2026-12-20","talks":3,"words":120}"""))
        return MockResponse().setHeader("Content-Type", "application/json").setBody(stats.toString())
    }

    private fun described(text: String) =
        step("\"$text\" is spoken") {
            compose.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun `the share tile is spoken with its number and a first week says First talk`() {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to { statsWithTiles() },
                "GET /plan" to { FakeServer.answer("opening_with_step.json") },
            )
        joinAndContinue()
        see("Start talking")
        tapExact("Progress")

        described("Your share of the talking: 42 percent.")
        described("words per answer: 12")
        described("different words")
        see("First talk: 120 words. Compare next week.")
    }
}
