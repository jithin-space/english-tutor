package io.github.jithinspace.englishtutor.ui.connect

import io.github.jithinspace.englishtutor.data.auth.AuthState
import io.github.jithinspace.englishtutor.testing.FakeInviteRedeemer
import io.github.jithinspace.englishtutor.testing.FakeSettingsRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class JoinAddressTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun `a slash at the end of the address is dropped`() {
        assertEquals("https://tutor.example.org", cleanAddress("https://tutor.example.org/"))
        assertEquals("https://tutor.example.org", cleanAddress("  https://tutor.example.org//  "))
    }

    @Test
    fun `a path and a lone scheme are kept`() {
        assertEquals("https://tutor.example.org/app", cleanAddress("https://tutor.example.org/app"))
        assertEquals("https://", cleanAddress("https://"))
        assertEquals("", cleanAddress(""))
    }

    @Test
    fun `the field keeps the cleaned address`() {
        val viewModel = ConnectViewModel(FakeInviteRedeemer(), FakeSettingsRepository(), AuthState())

        viewModel.onAddressChange("https://tutor.example.org/")

        assertEquals("https://tutor.example.org", viewModel.state.value.address)
    }

    @Test
    fun `joining does not finish by itself`() {
        val viewModel = ConnectViewModel(FakeInviteRedeemer(), FakeSettingsRepository(), AuthState())

        assertFalse(viewModel.state.value.done)
    }
}
