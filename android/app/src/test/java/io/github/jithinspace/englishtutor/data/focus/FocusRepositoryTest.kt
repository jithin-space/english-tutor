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
    ) = SessionSummary("ok", emptyList(), errors, focusNext)

    @Test
    fun `prefers error patterns, else falls back to the focus lines, at most three`() {
        val errors = (1..5).map { ErrorNote("p$it", "e$it", "f$it") }

        assertEquals(listOf("p1", "p2", "p3"), focusAreasOf(summary(errors = errors)).map { it.title })
        assertEquals(listOf(FocusArea("Articles")), focusAreasOf(summary(focusNext = listOf("Articles"))))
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

            repository.replaceWith(summary(errors = listOf(ErrorNote("articles", "go to office", "the office"))))
            repository.replaceWith(summary())

            assertEquals(listOf(FocusArea("articles", "go to office", "the office")), repository.areas.first())
        }
}
