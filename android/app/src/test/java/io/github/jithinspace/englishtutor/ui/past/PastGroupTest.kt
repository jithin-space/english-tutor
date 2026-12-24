package io.github.jithinspace.englishtutor.ui.past

import io.github.jithinspace.englishtutor.data.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class PastGroupTest {
    private val zone = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private val clock = PastClock(now, zone, Locale.ENGLISH)

    private fun ago(days: Long) = now.minusSeconds(days * 86_400)

    private fun talk(
        id: String,
        at: Instant?,
        minutes: Float = 5f,
        share: Int? = 40,
    ) = Conversation(id, "Topic $id", at, minutes, share, false, null, null)

    @Test
    fun `groups are today, this week and earlier, in the server's order`() {
        val groups =
            groupConversations(
                listOf(talk("a", ago(0)), talk("b", ago(1)), talk("c", ago(6)), talk("d", ago(7)), talk("e", null)),
                clock,
            )

        assertEquals(listOf(PastGroup.Today, PastGroup.ThisWeek, PastGroup.Earlier), groups.map { it.first })
        assertEquals(listOf("b", "c"), groups[1].second.map { it.id })
        assertEquals(listOf("d", "e"), groups[2].second.map { it.id })
    }

    @Test
    fun `an empty group is left out`() {
        val groups = groupConversations(listOf(talk("d", ago(30))), clock)

        assertEquals(listOf(PastGroup.Earlier), groups.map { it.first })
    }

    @Test
    fun `day labels run from today to a date`() {
        fun label(at: Instant?) = dayLabel(at, clock, "Today", "Yesterday")

        assertEquals("Today", label(ago(0)))
        assertEquals("Yesterday", label(ago(1)))
        assertEquals("Sun", label(ago(3)))
        assertEquals("10 Dec", label(ago(14)))
        assertNull(label(null))
    }

    @Test
    fun `a short talk still reads as one minute and the share is a fraction`() {
        assertEquals(1, wholeMinutes(0.2f))
        assertEquals(8, wholeMinutes(7.6f))
        assertEquals(0.44f, shareOf(talk("a", ago(0), share = 44))!!, 0.001f)
        assertEquals(1f, shareOf(talk("a", ago(0), share = 130))!!, 0.001f)
        assertNull(shareOf(talk("a", ago(0), share = null)))
    }
}
