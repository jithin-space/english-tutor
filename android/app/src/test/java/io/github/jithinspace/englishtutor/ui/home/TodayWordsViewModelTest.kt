package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.TodayWord
import io.github.jithinspace.englishtutor.data.TodayWords
import io.github.jithinspace.englishtutor.data.words.WordsSource
import io.github.jithinspace.englishtutor.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private class FakeWords(
    var next: TodayWords? = null,
) : WordsSource {
    override suspend fun today(): TodayWords? = next
}

/** The Home card's words (#199): shown when there are some, nothing otherwise, and kept over a failed reload. */
class TodayWordsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val three =
        TodayWords(listOf(TodayWord("reliable", "can be trusted", "A reliable friend.", false)), 0, 1, 9, 12)

    @Test
    fun `no words shows nothing`() {
        val model = TodayWordsViewModel(FakeWords(null))

        model.refresh()

        assertNull(model.words.value)
    }

    @Test
    fun `the words are shown once they load`() {
        val model = TodayWordsViewModel(FakeWords(three))

        model.refresh()

        assertEquals(three, model.words.value)
    }

    @Test
    fun `a failed reload keeps the card that is shown`() {
        val source = FakeWords(three)
        val model = TodayWordsViewModel(source)
        model.refresh()

        source.next = null
        model.refresh()

        assertEquals(three, model.words.value)
    }
}
