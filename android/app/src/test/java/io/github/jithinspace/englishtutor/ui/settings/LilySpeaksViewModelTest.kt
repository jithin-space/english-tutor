package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.testing.FakeLilySpeaks
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The "Lily speaks" switch (#300): on until the learner mutes it, and the mute is kept. */
class LilySpeaksViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val speaks = FakeLilySpeaks()

    @Test
    fun `her voice is on until it is switched off`() =
        runTest {
            val viewModel = LilySpeaksViewModel(speaks)
            assertTrue(viewModel.enabled.value)

            viewModel.set(false)

            assertFalse(speaks.enabled.first())
            assertFalse(viewModel.enabled.value)
        }
}
