package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.KeepWorkingState
import io.github.jithinspace.englishtutor.data.api.FocusOutDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The pattern to keep working on, as GET /focus sends it (#203). */
class KeepWorkingTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun read(text: String) = json.decodeFromString<FocusOutDto>(text).toModel()

    @Test
    fun `a pattern is read with its state and talks`() {
        val focus =
            read(
                """{"focus":{"pattern":"articles","title":"Articles","state":"came_back","why":"It slipped back.",
                "example":"I saw a elephant.","fix":"an elephant","talks":4}}""",
            )

        assertEquals("Articles", focus?.title)
        assertEquals(KeepWorkingState.CameBack, focus?.state)
        assertEquals(4, focus?.talks)
    }

    @Test
    fun `no focus, a blank title or an unknown state shows nothing`() {
        assertNull(read("""{"focus":null}"""))
        assertNull(read("""{}"""))
        assertNull(read("""{"focus":{"title":" ","state":"working"}}"""))
        assertNull(read("""{"focus":{"title":"Articles","state":"fixed"}}"""))
    }
}
