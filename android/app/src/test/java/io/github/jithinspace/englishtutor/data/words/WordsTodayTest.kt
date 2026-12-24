package io.github.jithinspace.englishtutor.data.words

import io.github.jithinspace.englishtutor.data.api.SessionEndDto
import io.github.jithinspace.englishtutor.data.api.TurnDto
import io.github.jithinspace.englishtutor.data.api.WordsTodayDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Today's three words as the server sends them (#198, #199). */
class WordsTodayTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `the words, what is said and the week are read`() {
        val dto =
            json.decodeFromString<WordsTodayDto>(
                """{"words":[{"word":"reliable","meaning":"can be trusted","example":"A reliable friend.","said":true},
                {"word":"schedule","meaning":"a plan of times","example":"My schedule is full.","said":false}],
                "said":1,"total":2,"week_said":9,"week_total":12}""",
            )

        val words = dto.toModel()

        assertEquals(listOf("reliable", "schedule"), words?.words?.map { it.word })
        assertEquals(listOf(true, false), words?.words?.map { it.said })
        assertEquals(9, words?.weekSaid)
        assertEquals(12, words?.weekTotal)
    }

    @Test
    fun `no words or a total of zero means show nothing`() {
        assertNull(WordsTodayDto().toModel())
        assertNull(WordsTodayDto(words = emptyList(), total = 0).toModel())
        assertNull(json.decodeFromString<WordsTodayDto>("""{"words":[{"word":" "}],"total":3}""").toModel())
    }

    @Test
    fun `an answer and the end of a talk carry the words they ticked, and an old server none`() {
        val turn =
            json.decodeFromString<TurnDto>(
                """{"turn_id":1,"transcript":"a","reply":"b","words_said":["reliable"]}""",
            )
        val end = json.decodeFromString<SessionEndDto>("""{"session_id":"s","summary":"x","words_said":["schedule"]}""")
        val old = json.decodeFromString<TurnDto>("""{"turn_id":1,"transcript":"a","reply":"b"}""")

        assertEquals(listOf("reliable"), turn.wordsSaid)
        assertEquals(listOf("schedule"), end.wordsSaid)
        assertNull(end.words)
        assertEquals(emptyList<String>(), old.wordsSaid)
    }
}
