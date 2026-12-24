package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.jithinspace.englishtutor.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The first journey test (design: docs/e2e.md): the real app, real navigation, fake sound. A fresh install with
 * nothing saved must open on the page that connects to a tutor, not on Home.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class FirstLaunchJourneyTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `a fresh install opens on the page that connects to a tutor`() {
        hilt.inject()

        // The first page is chosen after the saved settings are read, so wait for it.
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Connect to your tutor").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Connect to your tutor").assertExists()
    }
}

private const val WAIT_MILLIS = 10_000L
