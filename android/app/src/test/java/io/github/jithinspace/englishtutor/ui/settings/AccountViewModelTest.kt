package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.testing.FakeAccountRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val account = FakeAccountRepository()

    @Test
    fun `shows who is signed in and where`() {
        val state = AccountViewModel(account).state.value

        assertTrue(state.loaded)
        assertEquals("Meera", state.displayName)
        assertEquals("tutor.example.org", state.host)
    }

    @Test
    fun `an owner phone with a pasted token has no name`() {
        account.name = null

        assertNull(AccountViewModel(account).state.value.displayName)
    }

    @Test
    fun `signing out leaves Settings even when the server could not be told`() {
        account.serverTold = false
        val viewModel = AccountViewModel(account)

        viewModel.signOut()

        assertEquals(1, account.signOuts)
        assertTrue(viewModel.state.value.signedOut)
        assertFalse(viewModel.state.value.serverTold)
        assertFalse(viewModel.state.value.signingOut)
    }
}
