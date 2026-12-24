package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.StatsDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** `progress` in GET /stats as the app reads it (#194). */
class ProgressMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun stats(progress: String?) =
        json.decodeFromString<StatsDto>(
            """{"current_streak_days":1,"practised_today":true,"practice_days_last_7":1""" +
                (progress?.let { ""","progress":$it""" } ?: "") + "}",
        )

    @Test
    fun `an old server has no progress`() {
        assertNull(stats(null).progress)
    }

    @Test
    fun `numbers, the starting point and the fillers direction are read`() {
        val progress =
            stats(
                """{"starting_point":{"since":"2026-12-20","talks":2,"words":84},
                "talking_share":{"value":44.0,"previous":38.0,"delta":6.0,"series":[40.0,null,44.0]},
                "words_per_answer":{"value":null,"need":"5 answers"},
                "fillers":{"direction":"down"},
                "unlocks":[{"id":"trends","unlocked":false,"need":"3 days"}],
                "mistakes":[]}""",
            ).progress?.toModel()

        assertEquals(LocalDate.parse("2026-12-20"), progress?.startingPoint?.since)
        assertEquals(84, progress?.startingPoint?.words)
        assertEquals(6.0, progress?.talkingShare?.delta)
        assertEquals(listOf(40.0, null, 44.0), progress?.talkingShare?.series)
        assertNull(progress?.wordsPerAnswer?.value)
        assertEquals("5 answers", progress?.wordsPerAnswer?.need)
        assertEquals(Direction.Down, progress?.fillers?.direction)
        assertEquals("3 days", progress?.unlocks?.single()?.need)
    }

    @Test
    fun `mistake states are read and an unknown one is left out`() {
        val progress =
            stats(
                """{"mistakes":[
                {"pattern":"articles","label":"Articles","example":"I went to market","fix":"the market","state":"working","talks":3},
                {"pattern":"tense","label":"Past tense","example":"I goed","fix":"I went","state":"came_back","talks":4},
                {"pattern":"x","label":"X","example":"e","fix":"f","state":"brand_new","talks":1}]}""",
            ).progress?.toModel()

        assertEquals(listOf(MistakeState.Working, MistakeState.CameBack), progress?.mistakes?.map { it.state })
    }

    @Test
    fun `no starting point and no direction stay empty`() {
        val progress =
            stats(
                """{"starting_point":null,"fillers":{"direction":null,"need":"200 words"}}""",
            ).progress?.toModel()

        assertNull(progress?.startingPoint)
        assertNull(progress?.fillers?.direction)
        assertEquals("200 words", progress?.fillers?.need)
    }
}
