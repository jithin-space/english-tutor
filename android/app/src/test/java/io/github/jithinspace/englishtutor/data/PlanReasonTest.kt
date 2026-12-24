package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.PlanDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The plan's optional one-line reason (#253): read when there, absent from an older server. */
class PlanReasonTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `the reason is read when the server sends it`() {
        val dto = json.decodeFromString<PlanDto>("""{"steps":[],"reason":"I'm putting new words first this week."}""")

        assertEquals("I'm putting new words first this week.", dto.reason)
    }

    @Test
    fun `an older server sends none`() {
        assertNull(json.decodeFromString<PlanDto>("""{"steps":[]}""").reason)
    }
}
