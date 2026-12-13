package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.data.ConnectionNotice
import io.github.jithinspace.englishtutor.data.ConnectionResult
import io.github.jithinspace.englishtutor.data.settings.ServerSettings
import io.github.jithinspace.englishtutor.testing.FakeConnectionChecker
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val checker = FakeConnectionChecker()
    private val notice = ConnectionNotice()

    private fun viewModel(repository: FakeSettingsRepository = FakeSettingsRepository()) =
        SettingsViewModel(repository, checker, notice)

    @Test
    fun `first launch has nothing saved`() {
        val state = viewModel().state.value

        assertFalse(state.loading)
        assertEquals("", state.serverUrl)
        assertFalse(state.hasSavedToken)
        assertNull(state.tokenHint)
    }

    @Test
    fun `reopening shows the saved URL and the end of the token, never the token`() {
        val state = viewModel(FakeSettingsRepository("https://tutor.example.org/", "secret-a3f9")).state.value

        assertEquals("https://tutor.example.org/", state.serverUrl)
        assertEquals("", state.tokenInput)
        assertTrue(state.hasSavedToken)
        assertEquals("a3f9", state.tokenHint)
    }

    @Test
    fun `tests, saves a normalised URL and trimmed token, then leaves after the success message`() =
        runTest {
            val repository = FakeSettingsRepository()
            val viewModel = viewModel(repository)
            viewModel.onServerUrlChange("https://tutor.example.org")
            viewModel.onTokenChange(" secret-token\n")

            viewModel.save()

            val state = viewModel.state.value
            assertEquals(ConnectionStatus.Connected(saved = true), state.status)
            assertFalse(state.saved)
            assertEquals(listOf(ServerSettings("https://tutor.example.org/", "secret-token")), checker.checked)
            assertEquals("secret-token", repository.savedToken())
            assertEquals("", state.tokenInput)

            advanceTimeBy(801)
            assertTrue(viewModel.state.value.saved)
            assertEquals("tutor.example.org", notice.host.value)
        }

    @Test
    fun `a failed test saves nothing and keeps what was typed`() {
        checker.result = ConnectionResult.WrongToken
        val repository = FakeSettingsRepository()
        val viewModel = viewModel(repository)
        viewModel.onServerUrlChange("https://tutor.example.org")
        viewModel.onTokenChange("bad")

        viewModel.save()

        val state = viewModel.state.value
        assertEquals(ConnectionStatus.Failed(ConnectionResult.WrongToken), state.status)
        assertEquals(0, repository.saveCount)
        assertEquals("bad", state.tokenInput)
        assertEquals("https://tutor.example.org", state.serverUrl)
        assertFalse(state.saved)
    }

    @Test
    fun `test only checks the server and does not save`() {
        val repository = FakeSettingsRepository("https://old.example.org/", "secret-token")
        val viewModel = viewModel(repository)

        viewModel.testOnly()

        assertEquals(ConnectionStatus.Connected(saved = false), viewModel.state.value.status)
        assertEquals(0, repository.saveCount)
        assertEquals("secret-token", checker.checked.single().token)
    }

    @Test
    fun `rejects an invalid URL and a missing token without calling the server`() {
        val repository = FakeSettingsRepository()
        val viewModel = viewModel(repository)

        viewModel.onServerUrlChange("http://tutor.example.org")
        viewModel.save()

        val state = viewModel.state.value
        assertTrue(state.urlInvalid)
        assertTrue(state.tokenMissing)
        assertTrue(checker.checked.isEmpty())
        assertEquals(0, repository.saveCount)
    }

    @Test
    fun `an empty token field keeps and tests the saved token`() {
        val repository = FakeSettingsRepository("https://old.example.org/", "secret-token")
        val viewModel = viewModel(repository)

        viewModel.onServerUrlChange("https://new.example.org/")
        viewModel.save()

        assertEquals("secret-token", repository.savedToken())
        assertEquals(ServerSettings("https://new.example.org/", "secret-token"), checker.checked.single())
    }

    @Test
    fun `the token can be shown and hidden`() {
        val viewModel = viewModel()

        viewModel.toggleTokenVisible()
        assertTrue(viewModel.state.value.tokenVisible)
        viewModel.toggleTokenVisible()
        assertFalse(viewModel.state.value.tokenVisible)
    }

    @Test
    fun `leaving during the success message cancels the jump to Home`() =
        runTest {
            val viewModel = viewModel()
            viewModel.onServerUrlChange("https://tutor.example.org")
            viewModel.onTokenChange("secret-token")
            viewModel.save()

            viewModel.onLeft()
            advanceTimeBy(2_000)

            assertFalse(viewModel.state.value.saved)
            assertEquals(ConnectionStatus.Idle, viewModel.state.value.status)
            assertNull(notice.host.value)
        }
}
