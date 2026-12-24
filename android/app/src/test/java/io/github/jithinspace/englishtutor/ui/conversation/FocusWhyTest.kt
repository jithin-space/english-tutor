package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.api.SessionEndDto
import io.github.jithinspace.englishtutor.data.toModel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** The reason and the better way to say it for each thing to practise (#195), absent from an older server. */
class FocusWhyTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun read(text: String): SessionSummary = json.decodeFromString<SessionEndDto>(text).toModel()

    @Test
    fun `why and example come with the focus areas, in the same order`() {
        val summary =
            read(
                """{"session_id":"s","summary":"x","focus_next":["a","b"],"focus_why":["It slips.",""],
                "focus_example":["an apple",""]}""",
            )

        assertEquals("It slips.", focusWhy(summary, 0))
        assertEquals("an apple", focusExample(summary, 0))
    }

    @Test
    fun `blank text and a missing entry are nothing to draw`() {
        val summary =
            read("""{"session_id":"s","summary":"x","focus_next":["a","b"],"focus_why":[" "],"focus_example":[""]}""")

        assertEquals("", focusWhy(summary, 0))
        assertEquals("", focusExample(summary, 0))
        assertEquals("", focusWhy(summary, 1))
        assertEquals("", focusExample(summary, 1))
    }

    @Test
    fun `an older server sends neither`() {
        val summary = read("""{"session_id":"s","summary":"x","focus_next":["a"]}""")

        assertEquals("", focusWhy(summary, 0))
        assertEquals("", focusExample(summary, 0))
    }
}
