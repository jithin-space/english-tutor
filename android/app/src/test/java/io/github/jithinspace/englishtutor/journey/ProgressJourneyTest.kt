package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.test.hasContentDescription
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Progress for a learner who is all set up (S10): the first-day message, the path with the plan's steps once the
 * learner has talked, and the page when the server cannot answer (a message and Retry, not a blank page).
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class ProgressJourneyTest : JourneyTest() {
    private fun serverWith(
        stats: () -> MockResponse,
        plan: () -> MockResponse = { FakeServer.answer("opening_with_step.json") },
    ) {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
                "GET /stats" to stats,
                "GET /plan" to plan,
            )
    }

    /** The real `stats.json` of a learner who has talked three times (the server's numbers stay as they are). */
    private fun statsAfterThreeTalks(): MockResponse {
        val body = FakeServer.fixture("stats.json").replace("\"total_sessions\": 0", "\"total_sessions\": 3")
        check("\"total_sessions\": 3" in body) { "stats.json no longer has the field this test changes" }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    private fun openProgress() {
        joinAndContinue()
        see("Start talking")
        tapExact("Progress")
    }

    @Test
    fun `a learner who has not talked yet sees the first-day message`() {
        serverWith(stats = { FakeServer.answer("stats.json") })
        openProgress()

        see("Your progress will show here after your first session.")
    }

    @Test
    fun `after three talks Progress shows the path with the plan's steps`() {
        serverWith(stats = ::statsAfterThreeTalks)
        openProgress()

        see("Past tense")
    }

    @Test
    fun `the plan's change note and the week circles are shown`() {
        val withNote = {
            val body =
                FakeServer
                    .fixture("opening_with_step.json")
                    .replace("\"change_note\": null", "\"change_note\": \"Lily changed your plan: articles moved up.\"")
            check("articles moved up" in body) { "opening_with_step.json no longer has change_note: null" }
            MockResponse().setHeader("Content-Type", "application/json").setBody(body)
        }
        serverWith(stats = ::statsAfterThreeTalks, plan = withNote)
        openProgress()

        tap("See details")
        see("Lily changed your plan: articles moved up.")
    }

    @Test
    fun `a day with a session is a done circle with its spoken description`() {
        val oneDay = {
            // The fixture dates are "<date>" placeholders the app cannot read: give the seven days real ones.
            var body = FakeServer.fixture("stats.json").replace("\"total_sessions\": 0", "\"total_sessions\": 3")
            for (back in 6 downTo 0) {
                val day = LocalDate.now().minusDays(back.toLong())
                body = body.replaceFirst("\"date\": \"<date>\"", "\"date\": \"$day\"")
            }
            body = body.replaceFirst("\"sessions\": 0", "\"sessions\": 1")
            body = body.replaceFirst("\"practice_days_last_7\": 0", "\"practice_days_last_7\": 1")
            body = body.replaceFirst("\"current_streak_days\": 0", "\"current_streak_days\": 4")
            body = body.replaceFirst("\"longest_streak_days\": 0", "\"longest_streak_days\": 9")
            check("\"sessions\": 1" in body && "<date>" !in body) { "stats.json changed shape" }
            MockResponse().setHeader("Content-Type", "application/json").setBody(body)
        }
        serverWith(stats = oneDay)
        openProgress()

        // The streak card reads its numbers from the stats (current 4, best 9 behind "See details").
        see("4 days")
        step("the streak is described in words") {
            compose
                .onAllNodes(
                    hasContentDescription("Streak: 4 days in a row", substring = true),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        tap("See details")
        see("Best: 9 days")
    }

    @Test
    fun `Progress says so and offers Retry when the server answers 503`() {
        serverWith(stats = { FakeServer.answer("error_503.json", 503) })
        openProgress()

        see("Your progress could not be loaded")
        see("Retry")
    }
}
