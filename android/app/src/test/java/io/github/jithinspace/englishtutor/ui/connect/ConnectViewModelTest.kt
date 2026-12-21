package io.github.jithinspace.englishtutor.ui.connect

import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.auth.InviteLink
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.data.auth.JoinResult
import io.github.jithinspace.englishtutor.testing.FakeInviteRedeemer
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConnectViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val redeemer = FakeInviteRedeemer()
    private val settings = FakeSettingsRepository()

    private val authState = AuthState()

    private fun viewModel() = ConnectViewModel(redeemer, settings, authState)

    private fun ConnectViewModel.fill(
        address: String = "https://tutor.example.org",
        code: String = "ABCD-EFGH",
    ) {
        onAddressChange(address)
        onCodeChange(code)
    }

    /** The Join button and then the one tap in the confirmation. */
    private fun ConnectViewModel.joinConfirmed() {
        join()
        confirmJoin()
    }

    @Test
    fun `join needs both an address and a code`() {
        val viewModel = viewModel()
        viewModel.onAddressChange("https://tutor.example.org")

        assertFalse(viewModel.state.value.canJoin)
        viewModel.joinConfirmed()

        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `a typed code is trimmed and sent with the normalized address`() {
        val viewModel = viewModel()
        viewModel.fill(address = " https://tutor.example.org ", code = " abcd-EFGH \n")

        viewModel.joinConfirmed()

        assertEquals(listOf("https://tutor.example.org/" to "abcd-EFGH"), redeemer.calls)
        assertTrue(viewModel.state.value.status is JoinStatus.Joined)
    }

    @Test
    fun `a plain http address is refused before anything is sent`() {
        val viewModel = viewModel()
        viewModel.fill(address = "http://tutor.example.org")

        viewModel.joinConfirmed()

        assertTrue(viewModel.state.value.addressInvalid)
        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `success shows the name and then leaves when tapped`() {
        val viewModel = viewModel()
        viewModel.fill()

        viewModel.joinConfirmed()

        assertEquals(JoinStatus.Joined("Meera", "Lily"), viewModel.state.value.status)
        assertEquals("", viewModel.state.value.code)
        assertFalse(viewModel.state.value.done)
        viewModel.onContinue()
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `each problem is kept for the screen to explain`() {
        val problems =
            listOf(
                JoinProblem.WrongCode,
                JoinProblem.Expired,
                JoinProblem.Disabled,
                JoinProblem.Offline,
                JoinProblem.WrongAddress,
                JoinProblem.Timeout,
                JoinProblem.Server(500),
            )
        for (problem in problems) {
            redeemer.result = JoinResult.Failed(problem)
            val viewModel = viewModel()
            viewModel.fill()

            viewModel.joinConfirmed()

            assertEquals(problem.toString(), JoinStatus.Failed(problem), viewModel.state.value.status)
            assertTrue(viewModel.state.value.canJoin)
        }
    }

    @Test
    fun `too many tries blocks Join for five minutes`() {
        redeemer.result = JoinResult.Failed(JoinProblem.TooManyTries)
        val viewModel = viewModel()
        viewModel.fill()

        viewModel.joinConfirmed()

        assertEquals(COOLDOWN_SECONDS, viewModel.state.value.cooldownSeconds)
        assertFalse(viewModel.state.value.canJoin)
    }

    @Test
    fun `while checking Join is off and a second tap sends nothing`() {
        redeemer.gate = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.fill()

        viewModel.joinConfirmed()
        viewModel.joinConfirmed()

        assertTrue(viewModel.state.value.checking)
        assertFalse(viewModel.state.value.canJoin)
        assertEquals(1, redeemer.calls.size)
        redeemer.gate?.complete(Unit)
    }

    @Test
    fun `the address of the last server is filled in`() {
        val withServer = FakeSettingsRepository(url = "https://old.example.org/", token = "t")

        val viewModel = ConnectViewModel(redeemer, withServer, authState)

        assertEquals("https://old.example.org/", viewModel.state.value.address)
    }

    @Test
    fun `the signed-out line shows after a refused token and goes when the learner joins again`() {
        authState.onTokenRefused()
        val viewModel = viewModel()
        assertTrue(viewModel.signedOutNotice.value)

        viewModel.fill()
        viewModel.joinConfirmed()

        assertFalse(viewModel.signedOutNotice.value)
    }

    @Test
    fun `a scanned invite fills the fields and asks for one tap, sending nothing`() {
        val viewModel = viewModel()

        viewModel.onScanned(InviteLink("https://tutor.example.org/", "ABCD-EFGH"))

        assertTrue(redeemer.calls.isEmpty())
        val pending = viewModel.state.value.pending
        assertEquals("tutor.example.org", pending?.host)
        assertTrue(pending?.fromScan == true)
        assertEquals("https://tutor.example.org/", viewModel.state.value.address)
    }

    @Test
    fun `Join in the confirmation sends the code once`() {
        val viewModel = viewModel()
        viewModel.onScanned(InviteLink("https://tutor.example.org/", "ABCD-EFGH"))

        viewModel.confirmJoin()
        viewModel.confirmJoin()

        assertEquals(listOf("https://tutor.example.org/" to "ABCD-EFGH"), redeemer.calls)
        assertTrue(viewModel.state.value.status is JoinStatus.Joined)
        assertNull(viewModel.state.value.pending)
    }

    @Test
    fun `Cancel sends nothing and goes back to the camera after a scan`() {
        val viewModel = viewModel()
        viewModel.onScanned(InviteLink("https://tutor.example.org/", "ABCD-EFGH"))

        val backToCamera = viewModel.cancelJoin()

        assertTrue(backToCamera)
        assertTrue(redeemer.calls.isEmpty())
        assertNull(viewModel.state.value.pending)
        assertEquals(JoinStatus.Idle, viewModel.state.value.status)
    }

    @Test
    fun `typing the address asks for the same tap, and Cancel stays on the form`() {
        val viewModel = viewModel()
        viewModel.fill()

        viewModel.join()

        assertEquals(
            "tutor.example.org",
            viewModel.state.value.pending
                ?.host,
        )
        assertFalse(viewModel.cancelJoin())
        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `a scan while the question is open does not start a second join`() {
        val viewModel = viewModel()
        viewModel.onScanned(InviteLink("https://tutor.example.org/", "ABCD-EFGH"))

        viewModel.onScanned(InviteLink("https://evil.example.net/", "ZZZZ"))
        viewModel.confirmJoin()

        assertEquals(1, redeemer.calls.size)
    }

    @Test
    fun `the server this phone already uses is not asked about again`() {
        val withServer = FakeSettingsRepository(url = "https://tutor.example.org/", token = "t")
        val viewModel = ConnectViewModel(redeemer, withServer, authState)
        viewModel.fill(address = "https://tutor.example.org")

        viewModel.join()

        assertNull(viewModel.state.value.pending)
        assertEquals(1, redeemer.calls.size)
    }

    @Test
    fun `a different server is asked about, and odd hosts are shown as written`() {
        val withServer = FakeSettingsRepository(url = "https://tutor.example.org/", token = "t")
        val viewModel = ConnectViewModel(redeemer, withServer, authState)
        viewModel.fill(address = "https://xn--tutr-bra.example.org:8443")

        viewModel.join()

        assertEquals(
            "xn--tutr-bra.example.org:8443",
            viewModel.state.value.pending
                ?.host,
        )
        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `an address with a user name or password is refused`() {
        val viewModel = viewModel()
        viewModel.fill(address = "https://tutor.example.org@evil.example.net")
        viewModel.join()
        assertTrue(viewModel.state.value.addressInvalid)

        viewModel.onAddressChange("https://user:secret@tutor.example.org")
        viewModel.join()

        assertTrue(viewModel.state.value.addressInvalid)
        assertNull(viewModel.state.value.pending)
        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `a refused camera permission is remembered so the page can say so`() {
        val viewModel = viewModel()

        viewModel.onCameraDenied()

        assertTrue(viewModel.state.value.cameraDenied)
    }
}
