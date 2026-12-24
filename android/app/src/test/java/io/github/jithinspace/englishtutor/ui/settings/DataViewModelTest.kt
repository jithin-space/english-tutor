package io.github.jithinspace.englishtutor.ui.settings

import io.github.jithinspace.englishtutor.data.Outcome
import io.github.jithinspace.englishtutor.data.TutorError
import io.github.jithinspace.englishtutor.testing.FakeTutorRepository
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Export and erase from Settings (#309): confirm is the screen's job; the server decides what is erased. */
class DataViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeTutorRepository()
    private val viewModel by lazy { DataViewModel(repository) }

    @Test
    fun `an export is handed to the writer and reported as saved`() {
        repository.exportResult = Outcome.Success("""{"profile":{}}""")
        var written: String? = null

        viewModel.export {
            written = it
            true
        }

        assertEquals("""{"profile":{}}""", written)
        assertEquals(DataMessage.ExportSaved, viewModel.state.value.message)
        assertFalse(viewModel.state.value.busy)
    }

    @Test
    fun `a file that could not be written is not reported as saved`() {
        repository.exportResult = Outcome.Success("{}")

        viewModel.export { false }

        assertEquals(DataMessage.ExportNotSaved, viewModel.state.value.message)
    }

    @Test
    fun `an export that fails writes nothing`() {
        repository.exportResult = Outcome.Failure(TutorError.Network)
        var called = false

        viewModel.export {
            called = true
            true
        }

        assertFalse(called)
        assertEquals(DataMessage.ExportFailed, viewModel.state.value.message)
    }

    @Test
    fun `a successful erase tells the screen to leave`() {
        repository.eraseResult = Outcome.Success(Unit)

        viewModel.erase()

        assertTrue(repository.erased)
        assertTrue(viewModel.state.value.erased)
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun `erase offline keeps the account and says so`() {
        repository.eraseResult = Outcome.Failure(TutorError.Network)

        viewModel.erase()

        assertFalse(viewModel.state.value.erased)
        assertEquals(DataMessage.EraseOffline, viewModel.state.value.message)
    }

    @Test
    fun `the owner account says it cannot be erased here`() {
        repository.eraseResult = Outcome.Failure(TutorError.OwnerAccount)

        viewModel.erase()

        assertFalse(viewModel.state.value.erased)
        assertEquals(DataMessage.EraseOwner, viewModel.state.value.message)
    }

    @Test
    fun `any other failure keeps the account`() {
        repository.eraseResult = Outcome.Failure(TutorError.Server(500, null))

        viewModel.erase()

        assertFalse(viewModel.state.value.erased)
        assertEquals(DataMessage.EraseFailed, viewModel.state.value.message)
    }
}
