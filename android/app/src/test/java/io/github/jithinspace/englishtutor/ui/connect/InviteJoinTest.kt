package io.github.jithinspace.englishtutor.ui.connect

import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.data.auth.IncomingInvite
import io.github.jithinspace.englishtutor.data.auth.InviteLink
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.data.auth.JoinResult
import io.github.jithinspace.englishtutor.testing.FakeInviteRedeemer
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InviteJoinTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val redeemer = FakeInviteRedeemer()
    private val settings = FakeSettingsRepository()

    private fun viewModel() = ConnectViewModel(redeemer, settings, AuthState())

    private val link = IncomingInvite(InviteLink("https://tutor.example.org/", "ABCD-EFGH"))

    @Test
    fun `an invite link sends nothing until Join is tapped`() {
        val viewModel = viewModel()

        viewModel.openInvite(link)

        assertEquals(
            "tutor.example.org",
            viewModel.state.value.invite
                ?.host,
        )
        assertTrue(redeemer.calls.isEmpty())
        assertEquals(JoinStatus.Idle, viewModel.state.value.status)
    }

    @Test
    fun `Join on the invite page redeems without a second confirmation`() {
        val viewModel = viewModel()
        viewModel.openInvite(link)

        viewModel.joinInvite()

        assertEquals(1, redeemer.calls.size)
        assertNull(viewModel.state.value.pending)
        assertTrue(viewModel.state.value.status is JoinStatus.Joined)
        assertFalse(viewModel.state.value.done)
    }

    @Test
    fun `a link that is not a valid invite is marked bad and nothing is sent`() {
        val viewModel = viewModel()

        viewModel.openInvite(IncomingInvite(null))
        viewModel.joinInvite()

        assertTrue(viewModel.state.value.inviteBad)
        assertNull(viewModel.state.value.invite)
        assertTrue(redeemer.calls.isEmpty())
    }

    @Test
    fun `a link with a password in the address is not an invite`() {
        val viewModel = viewModel()

        viewModel.openInvite(IncomingInvite(InviteLink("https://user:pass@tutor.example.org/", "ABCD")))

        assertTrue(viewModel.state.value.inviteBad)
    }

    @Test
    fun `a used invite is reported as a problem for the error page`() {
        redeemer.result = JoinResult.Failed(JoinProblem.Expired)
        val viewModel = viewModel()
        viewModel.openInvite(link)

        viewModel.joinInvite()

        assertEquals(JoinStatus.Failed(JoinProblem.Expired), viewModel.state.value.status)
        assertNotNull(viewModel.state.value.invite)
    }
}
