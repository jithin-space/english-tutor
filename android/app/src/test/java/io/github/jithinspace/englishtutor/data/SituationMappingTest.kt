package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.SituationDto
import io.github.jithinspace.englishtutor.data.api.SituationListDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** GET /situations to the model: tolerant of missing and unknown values; a card starts as `c:<id>`. */
class SituationMappingTest {
    @Test
    fun `cards keep their order and the ones with no id or title are dropped`() {
        val list =
            SituationListDto(
                listOf(
                    SituationDto("standup", "Team stand-up", "Share your update", "people"),
                    SituationDto("", "No id"),
                    SituationDto("bank", ""),
                    SituationDto("airport", "At the airport", "Lost luggage", "rocket"),
                ),
            )

        val cards = list.toModels()

        assertEquals(listOf("standup", "airport"), cards.map { it.id })
        assertEquals("rocket", cards.last().icon)
    }

    @Test
    fun `a card starts a session as the suggestion c colon id`() {
        assertEquals("c:airport", Situation("airport", "At the airport", "", "").suggestionId)
    }

    @Test
    fun `an empty list gives no cards`() {
        assertTrue(SituationListDto().toModels().isEmpty())
    }
}
