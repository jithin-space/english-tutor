package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * nothing saved must open on the join page, not on Home.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class FirstLaunchJourneyTest {
    @get:Rule(order = -1)
    val wholeFailure = ShowWholeFailure()

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `a fresh install opens on the join page`() {
        hilt.inject()

        // The first page is chosen after the saved settings are read, so wait for it.
        try {
            compose.waitUntil(WAIT_MILLIS) { compose.shows("Join with your invite") }
        } catch (error: ComposeTimeoutException) {
            // A failed journey says what the learner saw instead (the last screen's text).
            throw AssertionError("No join page. The screen showed:\n" + compose.screenText(), error)
        }
    }
}

private const val WAIT_MILLIS = 10_000L
