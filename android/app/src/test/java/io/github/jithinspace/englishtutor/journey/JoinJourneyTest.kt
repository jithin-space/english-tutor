package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.jithinspace.englishtutor.MainActivity
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** S1 of the journey design (docs/e2e.md): joining by typing the address and the invite code. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class JoinJourneyTest {
    @get:Rule(order = -1)
    val wholeFailure = ShowWholeFailure()

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var server: MockWebServer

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

    @Test
    fun `typing a good address and code joins and greets by name`() {
        server.enqueue(FakeServer.answer("join.json"))
        typeInvite(code = "TESTCODE")

        step("the Join button asks to confirm the server") { compose.shows("Join this tutor?") }
        step("the sheet shows the address in full") { compose.shows("localhost:${server.port}") }
        pressJoinInSheet()

        step("the learner is greeted by the name the server sent") { compose.shows("You're in, Asha.") }
        val request = server.takeRequest()
        check(request.path?.contains("redeem") == true) { "Asked the wrong place: ${request.path}" }
    }

    @Test
    fun `a wrong code says so in plain words`() {
        // The real answer for a code that does not work (the server answers 404, code "invite_invalid").
        server.enqueue(FakeServer.answer("join_used_again.json", status = 404))
        typeInvite(code = "WRONG")
        step("the Join button asks to confirm the server") { compose.shows("Join this tutor?") }
        pressJoinInSheet()

        step("the wrong-code message") { compose.shows("That code is not right") }
    }

    private fun typeInvite(code: String) {
        step("the join page") { compose.shows("Join with your invite") }
        compose.onNode(hasText("Type")).performSemanticsAction(SemanticsActions.OnClick)
        step("the type view") { compose.shows("Server address") }
        compose.onNode(hasText("Server address")).performTextInput(FakeServer.address(server))
        compose.onNode(hasText("Invite code")).performTextInput(code)
        // The page button is the only "Join" while no sheet is open.
        compose.onNode(hasText("Join")).performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The sheet's button is the last "Join" on screen. */
    private fun pressJoinInSheet() {
        compose.onAllNodes(hasText("Join")).onLast().performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Waits for [what] to be on screen. A failed step names itself and prints what the learner saw instead. */
    private fun step(
        name: String,
        what: () -> Boolean,
    ) {
        try {
            compose.waitUntil(WAIT_MILLIS) { what() }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Step failed: $name. The screen showed:\n" + compose.screenText(), error)
        }
    }
}

private const val WAIT_MILLIS = 10_000L
