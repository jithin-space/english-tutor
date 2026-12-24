package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.IdeaDto
import io.github.jithinspace.englishtutor.data.api.OpeningDto
import io.github.jithinspace.englishtutor.data.api.SuggestionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GET /opening to the model: up to three ideas, tolerant of missing and unknown values, and the old suggestion. */
class OpeningMappingTest {
    private fun idea(
        id: String,
        title: String = "Title $id",
        icon: String = "spark",
    ) = IdeaDto(id = id, title = title, why = "Because", icon = icon, kind = "step")

    @Test
    fun `ideas are kept in order, at most three, and ones with no title or id are dropped`() {
        val dto =
            OpeningDto(
                suggestions = listOf(idea("a"), idea("", "No id"), idea("b", ""), idea("c"), idea("d"), idea("e")),
            )

        val opening = dto.toModel()

        assertEquals(listOf("a", "c", "d"), opening.ideas.map { it.id })
    }

    @Test
    fun `an unknown icon key is kept for the screen to show neutrally`() {
        val opening = OpeningDto(suggestions = listOf(idea("a", icon = "rocket"))).toModel()

        assertEquals("rocket", opening.ideas.single().icon)
    }

    @Test
    fun `an older server with only a suggestion gives one idea from it`() {
        val opening = OpeningDto(suggestion = SuggestionDto("s1", "topic", "Articles", "Often wrong")).toModel()

        assertEquals(listOf("s1"), opening.ideas.map { it.id })
        assertEquals("Articles", opening.ideas.single().title)
    }

    @Test
    fun `nothing at all gives no ideas`() {
        assertTrue(OpeningDto().toModel().ideas.isEmpty())
    }
}
