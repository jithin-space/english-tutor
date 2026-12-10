package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun `loads the saved URL but never the token`() {
        val viewModel = SettingsViewModel(FakeSettingsRepository("https://tutor.example.org/", "secret-token"))

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals("https://tutor.example.org/", state.serverUrl)
        assertEquals("", state.tokenInput)
        assertTrue(state.hasSavedToken)
    }

    @Test
    fun `saves a normalised URL and the token`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.onServerUrlChange("https://tutor.example.org")
        viewModel.onTokenChange(" secret-token ")
        viewModel.save()

        val state = viewModel.state.value
        assertTrue(state.saved)
        assertEquals("", state.tokenInput)
        assertEquals("https://tutor.example.org/", state.serverUrl)
        assertEquals("secret-token", repository.savedToken())
    }

    @Test
    fun `rejects an invalid URL and a missing token`() {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.onServerUrlChange("http://tutor.example.org")
        viewModel.save()

        val state = viewModel.state.value
        assertTrue(state.urlInvalid)
        assertTrue(state.tokenMissing)
        assertFalse(state.saved)
        assertEquals(0, repository.saveCount)
    }

    @Test
    fun `an empty token field keeps the saved token`() {
        val repository = FakeSettingsRepository("https://old.example.org/", "secret-token")
        val viewModel = SettingsViewModel(repository)

        viewModel.onServerUrlChange("https://new.example.org/")
        viewModel.save()

        assertTrue(viewModel.state.value.saved)
        assertEquals("secret-token", repository.savedToken())
    }
}
