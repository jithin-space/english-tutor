package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.KeepWorkingState
import io.github.jithinspace.englishtutor.data.words.KeepWorkingSource
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private class FakeKeepWorking(
    var next: KeepWorking? = null,
) : KeepWorkingSource {
    override suspend fun current(): KeepWorking? = next
}

/** Home's "Keep working on" card (#203): shown when there is a pattern, kept over a failed reload. */
class KeepWorkingViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val articles = KeepWorking("Articles", KeepWorkingState.Working, "Often missed.", "a elephant", "an", 3)

    @Test
    fun `no pattern shows nothing`() {
        val model = KeepWorkingViewModel(FakeKeepWorking())

        model.refresh()

        assertNull(model.focus.value)
    }

    @Test
    fun `a pattern is shown and kept when the reload fails`() {
        val source = FakeKeepWorking(articles)
        val model = KeepWorkingViewModel(source)
        model.refresh()

        source.next = null
        model.refresh()

        assertEquals(articles, model.focus.value)
    }
}
