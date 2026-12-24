package io.github.jithinspace.englishtutor.ui.consent

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeConsentRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConsentViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeConsentRepository()
    private val viewModel = ConsentViewModel(repository)

    @Test
    fun `continue stays off until both ticks are set`() {
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onAdultChange(true)
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onAgreedChange(true)
        assertTrue(viewModel.state.value.canContinue)
        viewModel.onAdultChange(false)
        assertFalse(viewModel.state.value.canContinue)
    }

    @Test
    fun `continue with one tick saves nothing`() {
        viewModel.onAgreedChange(true)

        viewModel.onContinue()

        assertEquals(0, repository.accepts)
        assertFalse(viewModel.state.value.done)
    }

    @Test
    fun `both ticks save once and finish`() {
        viewModel.onAdultChange(true)
        viewModel.onAgreedChange(true)

        viewModel.onContinue()

        assertEquals(1, repository.accepts)
        assertTrue(viewModel.state.value.done)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a failed save keeps the ticks, shows the error and can be tried again`() {
        repository.acceptResult = Outcome.Failure(TutorError.Network)
        viewModel.onAdultChange(true)
        viewModel.onAgreedChange(true)

        viewModel.onContinue()

        val failed = viewModel.state.value
        assertEquals(TutorError.Network, failed.error)
        assertFalse(failed.done)
        assertTrue(failed.canContinue)

        repository.acceptResult = Outcome.Success(Unit)
        viewModel.onContinue()

        assertEquals(2, repository.accepts)
        assertTrue(viewModel.state.value.done)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `changing a tick clears the error`() {
        repository.acceptResult = Outcome.Failure(TutorError.Timeout)
        viewModel.onAdultChange(true)
        viewModel.onAgreedChange(true)
        viewModel.onContinue()

        viewModel.onAgreedChange(false)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `one point is open at a time and a second tap closes it`() {
        assertNull(viewModel.state.value.open)

        viewModel.onTogglePoint(ConsentPoint.Voice)
        assertEquals(ConsentPoint.Voice, viewModel.state.value.open)

        viewModel.onTogglePoint(ConsentPoint.Operator)
        assertEquals(ConsentPoint.Operator, viewModel.state.value.open)

        viewModel.onTogglePoint(ConsentPoint.Operator)
        assertNull(viewModel.state.value.open)
    }

    @Test
    fun `reading the points does not tick anything`() {
        ConsentPoint.entries.forEach(viewModel::onTogglePoint)

        assertFalse(viewModel.state.value.adult)
        assertFalse(viewModel.state.value.agreed)
        assertFalse(viewModel.state.value.canContinue)
    }
}
