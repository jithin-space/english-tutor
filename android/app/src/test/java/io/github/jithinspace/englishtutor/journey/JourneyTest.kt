package io.github.jithinspace.englishtutor.journey

import android.Manifest
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import io.github.jithinspace.englishtutor.MainActivity
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.TestRule
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.TimeUnit

/**
 * What every journey test shares (design: docs/e2e.md): the real app under Hilt, a fake HTTPS server, steps that say
 * which one failed and what the learner saw, and the first steps most journeys start with (type the invite, join).
 */
abstract class JourneyTest {
    @get:Rule(order = -1)
    val wholeFailure = ShowWholeFailure()

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    /**
     * The phone before the app opens: the microphone is allowed (no journey stops at the system's question) and
     * animations are off (the "reduce motion" setting), so endless animations do not keep the test clock busy.
     */
    @get:Rule(order = 0)
    val microphone: TestRule =
        object : ExternalResource() {
            override fun before() {
                val app = RuntimeEnvironment.getApplication()
                shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
                Settings.Global.putFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    protected lateinit var server: MockWebServer

    private val savedHandler = Thread.getDefaultUncaughtExceptionHandler()

    @Before
    fun startServer() {
        // Makes a stray failure on another thread visible in the CI log, with its thread's name.
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            System.err.println("UNCAUGHT in ${thread.name}: ${error.stackTraceToString()}")
        }
        server = FakeServer.start()
        hilt.inject()
    }

    @After
    fun stopServer() {
        server.shutdown()
        Thread.setDefaultUncaughtExceptionHandler(savedHandler)
    }

    /** The server's own answer for a learner who is all set up, at [consent] (the version of the notice agreed to). */
    protected fun welcomedLearner(consent: Int): MockResponse {
        val body =
            FakeServer
                .fixture("profile.json")
                .replace("\"consent_version\": 3", "\"consent_version\": $consent")
                .replace("\"welcomed_at\": null", "\"welcomed_at\": \"<time>\"")
        check("\"welcomed_at\": \"<time>\"" in body) { "profile.json no longer has the field this test changes" }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    /** Every request the app made so far, in order (takes them off the server's list). */
    protected fun requests(): List<RecordedRequest> =
        generateSequence { server.takeRequest(QUIET_MILLIS, TimeUnit.MILLISECONDS) }.toList()

    /** Waits for [what] to be on screen. A failed step names itself and prints what the learner saw instead. */
    protected fun step(
        name: String,
        what: () -> Boolean,
    ) {
        try {
            compose.waitUntil(WAIT_MILLIS) { what() }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Step failed: $name. The screen showed:\n" + compose.screenText(), error)
        }
    }

    /** Waits until [text] is on screen. */
    protected fun see(text: String) = step("\"$text\" on screen") { compose.shows(text) }

    /** Taps the control whose text is [text] (the last one, when a sheet or dialog is above the page). */
    protected fun tap(text: String) {
        see(text)
        compose.onAllNodes(hasText(text, substring = true)).onLast().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Taps the control whose whole text is [text] (a longer line that only contains it is not it). */
    protected fun tapExact(text: String) {
        step("\"$text\" on screen") { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText(text)).onLast().performSemanticsAction(SemanticsActions.OnClick)
    }

    protected fun typeInto(
        label: String,
        text: String,
    ) {
        see(label)
        compose.onNode(hasText(label)).performTextInput(text)
    }

    /** Types the address and code on the join page and presses Join (the confirm sheet then opens). */
    protected fun typeInvite(code: String) {
        see("Join with your invite")
        tap("Type")
        typeInto("Server address", FakeServer.address(server))
        typeInto("Invite code", code)
        // The page button is the only "Join" while no sheet is open.
        compose.onNode(hasText("Join")).performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The sheet's button is the last "Join" on screen. */
    protected fun pressJoinInSheet() {
        compose.onAllNodes(hasText("Join")).onLast().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Joins with a good code and presses Continue on "You're in": the app then looks at what is still to do. */
    protected fun joinAndContinue() {
        typeInvite(code = "TESTCODE")
        see("Join this tutor?")
        pressJoinInSheet()
        see("You're in, Asha.")
        tapExact("Continue")
    }
}

private const val WAIT_MILLIS = 10_000L
private const val QUIET_MILLIS = 200L
