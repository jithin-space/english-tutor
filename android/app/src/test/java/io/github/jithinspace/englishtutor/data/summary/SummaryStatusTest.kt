package io.github.jithinspace.englishtutor.data.summary

import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryPart
import io.github.jithinspace.englishtutor.data.SummaryStatus
import io.github.jithinspace.englishtutor.data.api.SummaryStatusDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A summary prepared in the background and the lines Lily says on it (#291, #299). */
class SummaryStatusTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun read(text: String) = json.decodeFromString<SummaryStatusDto>(text).toStatus()

    @Test
    fun `pending stays pending`() {
        assertEquals(SummaryStatus.Pending, read("""{"status":"pending","result":null}"""))
    }

    @Test
    fun `ready brings the summary with its spoken lines`() {
        val status =
            read(
                """{"status":"ready","result":{"session_id":"s1","summary":"Good talk.","spoken":[
                {"text":"That went well.","tag":"summary.went_well","action":null},
                {"text":"Next, articles.","tag":"summary.next_step","action":"practise_next"},
                {"text":" ","tag":"summary.how_it_went"},
                {"text":"Bye.","tag":"something.new","action":"dance"}]}}""",
            )

        val lines = (status as SummaryStatus.Ready).summary.spoken
        assertEquals(listOf(SummaryPart.WentWell, SummaryPart.NextStep, null), lines.map { it.part })
        assertEquals(listOf(null, SummaryAction.PractiseNext, null), lines.map { it.action })
    }

    @Test
    fun `failed, ready without a result and an unknown status all count as failed`() {
        assertEquals(SummaryStatus.Failed, read("""{"status":"failed"}"""))
        assertEquals(SummaryStatus.Failed, read("""{"status":"ready"}"""))
        assertTrue(read("""{"status":"later"}""") is SummaryStatus.Failed)
    }
}
