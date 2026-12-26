package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import okhttp3.mockwebserver.MockResponse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Your profile with the welcome's lists: the saved choices are ticked, a tap is kept, Save sends them. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class ProfileJourneyTest : JourneyTest() {
    /** A learner who saved four goals (more than the three the list now allows) and one of their own words. */
    private fun savedProfile(): MockResponse {
        val body = JSONObject(welcomedLearner(consent = 3).getBody()!!.readUtf8())
        body.put("goals", "Job interviews, Daily life, Studying abroad, Confidence, learn to code")
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString())
    }

    private fun openProfile() {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { savedProfile() },
                "PUT /me" to { savedProfile() },
                "GET /me/keeps" to { FakeServer.answer("keeps.json") },
            )
        joinAndContinue()
        see("Start talking")
        step("the avatar on screen") {
            compose.onAllNodes(hasContentDescription("Settings and account")).fetchSemanticsNodes().isNotEmpty()
        }
        compose
            .onAllNodes(hasContentDescription("Settings and account"))
            .onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        tap("Your profile, level and goals")
        see("Why you practise")
    }

    private fun tickBox(label: String) =
        compose.onAllNodes(hasText(label, substring = true) and isToggleable()).onFirst()

    @Test
    fun `the saved goals are ticked, one can be unticked, and Save sends the rest`() {
        openProfile()
        see("Job interviews, Daily life, Studying abroad, Confidence, learn to code")

        tap("Why you practise")
        see("Why do you want better English?")
        // Four saved goals and typed words are more than the list allows: a ticked one can still be unticked.
        tickBox("Job interviews").assertIsOn()
        tickBox("Confidence").assertIsOn()
        tickBox("Meetings and calls").assertIsOff()
        see("learn to code")
        tickBox("Confidence").performSemanticsAction(SemanticsActions.OnClick)
        tickBox("Confidence").assertIsOff()
        tapExact("Done")

        tapExact("Save")
        see("Saved.")
        val put = requests().single { it.method == "PUT" && it.path == "/me" }
        val goals = JSONObject(put.body.readUtf8()).getString("goals")
        assertEquals("Job interviews, Studying abroad, Daily life, learn to code", goals)
    }

    @Test
    fun `the question mark next to a setting explains it and Got it closes it`() {
        openProfile()

        compose
            .onAllNodes(hasContentDescription("Explain daily target"))
            .onFirst()
            .performSemanticsAction(SemanticsActions.OnClick)
        see("Your streak does not depend on it.")
        tapExact("Got it")
        step("the explanation closed") { !compose.shows("Your streak does not depend on it.") }
    }
}
