package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings as a hub (S11): the tutor, the profile and four tiles on one screen, each tile opening a short page with
 * the rows that belong to it, and Back returning to the hub.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class SettingsJourneyTest : JourneyTest() {
    private fun openSettings() {
        server.dispatcher =
            FakeServer.routes(
                "POST /auth/redeem" to { FakeServer.answer("join.json") },
                "GET /me" to { welcomedLearner(consent = 3) },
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
    fun `the hub shows the four tiles and each opens its page and Back returns`() {
        openSettings()
        listOf("Practice", "Look & sound", "Your data", "Feedback").forEach { see(it) }

        tap("Talk button · Faster replies")
        see("Talk button")
        see("Faster replies")
        tapExact("Back")
        see("Sign out")

        tap("Download · Erase")
        see("Export my data")
        tapExact("Erase everything")
        see("Type ERASE to confirm")
        tapExact("Keep my data")
        tapExact("Back")

        tap("Theme · Voice")
        see("Theme")
        tapExact("Back")
        see("Sign out")
    }
}
