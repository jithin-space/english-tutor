package io.github.jithinspace.englishtutor.ui.welcome

import androidx.lifecycle.SavedStateHandle
import io.github.jithinspace.englishtutor.testing.FakeNameVoice
import io.github.jithinspace.englishtutor.testing.FakeProfileRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The work step: one suggested field or "Something else" with the learner's own words. */
class WorkTilesTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val handle = SavedStateHandle()
    private val viewModel by lazy { WelcomeViewModel(FakeProfileRepository(), handle, FakeNameVoice()) }

    private val state get() = viewModel.state.value

    @Test
    fun `a suggested field is the answer and closes Something else`() {
        viewModel.toggleWorkElse()
        viewModel.onWorkChange("Beekeeping")

        viewModel.pickWork(WorkField.Software)

        assertEquals("Software", state.work)
        assertFalse(state.workElse)
        assertTrue(state.work.isNotBlank())
    }

    @Test
    fun `Something else opens empty and needs words before Continue`() {
        viewModel.pickWork(WorkField.Finance)

        viewModel.toggleWorkElse()

        assertTrue(state.workElse)
        assertEquals("", state.work)
        viewModel.onWorkChange("Beekeeping")
        assertEquals("Beekeeping", state.work)
    }

    @Test
    fun `ticking Something else again closes it and forgets what was typed`() {
        viewModel.toggleWorkElse()
        viewModel.onWorkChange("Beekeeping")

        viewModel.toggleWorkElse()

        assertFalse(state.workElse)
        assertEquals("", state.work)
    }

    @Test
    fun `what the learner typed is limited to 40 characters`() {
        viewModel.toggleWorkElse()

        viewModel.onWorkChange("x".repeat(80))

        assertEquals(40, state.work.length)
    }

    @Test
    fun `Something else survives the app being closed`() {
        viewModel.toggleWorkElse()
        viewModel.onWorkChange("Beekeeping")

        val again = WelcomeViewModel(FakeProfileRepository(), handle, FakeNameVoice())

        assertTrue(again.state.value.workElse)
        assertEquals("Beekeeping", again.state.value.work)
    }
}
