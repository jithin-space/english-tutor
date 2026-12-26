package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings as one list: every setting one tap away; Your data and the pop-ups open in place. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class SettingsJourneyTest : JourneyTest() {
    private fun openSettings() {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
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
        see("Sign out")
    }

    @Test
    fun `the list has every setting one tap away and no Maya speaks switch`() {
        openSettings()
        listOf("Faster replies", "Listen first", "Talk button", "Theme", "Your data", "Feedback", "Privacy and about")
            .forEach { see(it) }
        check(!compose.shows("Maya speaks") && !compose.shows("Lily speaks")) { "the sound button is the one switch" }

        tapExact("Theme")
        see("Same as phone")
        tapExact("Dark")
        step("the pop-up closed and the row shows Dark") { !compose.shows("Same as phone") && compose.shows("Dark") }

        tapExact("Your data")
        see("Download my data")
        tapExact("Erase everything")
        see("Type ERASE to confirm")
        // The sheet is the safety: the button is off until the word is typed, and Keep my data erases nothing.
        compose.onAllNodes(hasText("Erase everything") and hasClickAction()).onLast().assertIsNotEnabled()
        tapExact("Keep my data")
        assertTrue("nothing was erased", requests().none { it.method == "DELETE" && it.path == "/me" })
    }

    @Test
    fun `Sign out asks first, says what is needed to come back and Stay signed in signs out nothing`() {
        openSettings()

        tapExact("Sign out")
        see("To sign in again, you will need a new code from the person who invited you.")
        tapExact("Stay signed in")
        step("the sheet is closed") { !compose.shows("Sign out?") }
        see("Faster replies")
    }

    @Test
    fun `What Lilibo keeps is plain text with Export and Erase links at the end`() {
        openSettings()

        tapExact("Privacy and about")
        tapExact("What Lilibo keeps")
        see("1. Your voice")
        see("Who sees it")
        check(!compose.shows("See details") && !compose.shows("I agree")) { "no consent buttons in Settings" }
        see("Export everything")
        tapExact("Erase everything")
        see("Type ERASE to confirm")
        tapExact("Keep my data")
        assertTrue("nothing was erased", requests().none { it.method == "DELETE" && it.path == "/me" })
    }
}
