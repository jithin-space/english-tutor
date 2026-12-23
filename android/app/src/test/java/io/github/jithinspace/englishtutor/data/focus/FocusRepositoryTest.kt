package io.github.jithinspace.englishtutor.data.focus

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.jithinspace.englishtutor.data.ErrorNote
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.data.SessionSummary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FocusRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun summary(
        errors: List<ErrorNote> = emptyList(),
        focusNext: List<String> = emptyList(),
        focusTitles: List<String> = emptyList(),
    ) = SessionSummary("ok", emptyList(), errors, focusNext, focusTitles)

    @Test
    fun `prefers error patterns, else falls back to the focus lines, at most three`() {
        val errors = (1..5).map { ErrorNote("p$it", "e$it", "f$it") }

        assertEquals(listOf("p1", "p2", "p3"), focusAreasOf(summary(errors = errors)).map { it.title })
        assertEquals(listOf(FocusArea("Articles")), focusAreasOf(summary(focusNext = listOf("Articles"))))
    }

    @Test
    fun `uses the server's short titles and keeps the full line as the detail`() {
        val areas =
            focusAreasOf(
                summary(
                    focusNext = listOf("Use the past tense when telling a story", "Articles"),
                    focusTitles = listOf("Past tense", ""),
                ),
            )

        assertEquals(
            listOf(
                FocusArea("Past tense", detail = "Use the past tense when telling a story"),
                FocusArea("Articles"),
            ),
            areas,
        )
    }

    @Test
    fun `falls back to the first three words of a long pattern and keeps the whole pattern as detail`() {
        val long = "Missing article before singular nouns"

        val area = focusAreasOf(summary(errors = listOf(ErrorNote(long, "I went to office", "the office")))).single()

        assertEquals("Missing article before", area.title)
        assertEquals(long, area.detail)
        assertEquals("I went to office", area.example)
    }

    @Test
    fun `a short pattern has no separate detail`() {
        val area = focusAreasOf(summary(errors = listOf(ErrorNote("articles", "e", "f")))).single()

        assertEquals("", area.detail)
    }

    @Test
    fun `keeps areas between app starts and keeps the old ones when a session has none`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    File(folder.root, "focus.preferences_pb")
                }
            val repository = DataStoreFocusRepository(dataStore)
            assertEquals(emptyList<FocusArea>(), repository.areas.first())

            val raw = ErrorNote("question_word_order", "go to office", "the office")
            repository.replaceWith(summary(errors = listOf(raw)))
            repository.replaceWith(summary())

            val plain = FocusArea("Question word order", "go to office", "the office")
            assertEquals(listOf(plain), repository.areas.first())
        }
}
