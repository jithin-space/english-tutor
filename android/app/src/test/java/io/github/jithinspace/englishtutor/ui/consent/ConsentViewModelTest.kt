package io.github.jithinspace.englishtutor.ui.consent

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.data.consent.LEGACY_NOTICE_VERSION
import io.github.jithinspace.englishtutor.testing.FakeConsentRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import io.github.jithinspace.englishtutor.testing.sampleKeeps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The consent page with the server's own words (notice 3): the version saved is the version that was shown. */
class ConsentViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeConsentRepository()

    // Built on first use: its init starts a coroutine, which needs the test dispatcher the rule sets.
    private val viewModel by lazy { ConsentViewModel(repository) }

    @Test
    fun `the words load and the page shows them`() {
        val notice = viewModel.state.value.notice

        assertEquals(Notice.Current(sampleKeeps()), notice)
    }

    @Test
    fun `continue needs the 18 tick and nothing else`() {
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onAdultChange(true)
        assertTrue(viewModel.state.value.canContinue)
        viewModel.onAdultChange(false)
        assertFalse(viewModel.state.value.canContinue)
    }

    @Test
    fun `without the tick nothing is saved`() {
        viewModel.onContinue()

        assertEquals(0, repository.accepts)
        assertFalse(viewModel.state.value.done)
    }

    @Test
    fun `agreeing saves the version of the words that were shown`() {
        repository.keepsResult = Outcome.Success(sampleKeeps(version = 4))
        viewModel.onAdultChange(true)

        viewModel.onContinue()

        assertEquals(listOf(4), repository.acceptedVersions)
        assertTrue(viewModel.state.value.done)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `an older server without the page gets the old page and the old version`() {
        repository.keepsResult = Outcome.Failure(TutorError.Server(404, null))

        assertEquals(Notice.Legacy, viewModel.state.value.notice)
        viewModel.onAdultChange(true)
        assertFalse("the old page also needs its second tick", viewModel.state.value.canContinue)
        viewModel.onAgreedChange(true)
        viewModel.onContinue()

        assertEquals(listOf(LEGACY_NOTICE_VERSION), repository.acceptedVersions)
    }

    @Test
    fun `words that cannot be loaded record nothing, and Try again loads them`() {
        repository.keepsResult = Outcome.Failure(TutorError.Network)

        assertEquals(Notice.Failed, viewModel.state.value.notice)
        viewModel.onAdultChange(true)
        assertFalse(viewModel.state.value.canContinue)
        viewModel.onContinue()
        assertEquals(0, repository.accepts)

        repository.keepsResult = Outcome.Success(sampleKeeps())
        viewModel.load()

        assertEquals(Notice.Current(sampleKeeps()), viewModel.state.value.notice)
        assertTrue(viewModel.state.value.canContinue)
    }

    @Test
    fun `a failed save keeps the tick, shows the error and can be tried again`() {
        repository.acceptResult = Outcome.Failure(TutorError.Network)
        viewModel.onAdultChange(true)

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
        viewModel.onContinue()

        viewModel.onAdultChange(false)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `see details turns the full sentences on and off`() {
        assertFalse(viewModel.state.value.details)
        viewModel.onToggleDetails()
        assertTrue(viewModel.state.value.details)
        viewModel.onToggleDetails()
        assertFalse(viewModel.state.value.details)
    }

    @Test
    fun `on the old page one point is open at a time and reading ticks nothing`() {
        repository.keepsResult = Outcome.Failure(TutorError.Server(404, null))
        viewModel.onTogglePoint(ConsentPoint.Voice)
        assertEquals(ConsentPoint.Voice, viewModel.state.value.open)
        viewModel.onTogglePoint(ConsentPoint.Operator)
        assertEquals(ConsentPoint.Operator, viewModel.state.value.open)
        viewModel.onTogglePoint(ConsentPoint.Operator)
        assertNull(viewModel.state.value.open)

        ConsentPoint.entries.forEach(viewModel::onTogglePoint)

        assertFalse(viewModel.state.value.adult)
        assertFalse(viewModel.state.value.agreed)
        assertFalse(viewModel.state.value.canContinue)
    }
}
