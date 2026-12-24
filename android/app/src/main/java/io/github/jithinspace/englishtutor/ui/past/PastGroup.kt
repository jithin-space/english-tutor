package io.github.jithinspace.englishtutor.ui.past

import io.github.jithinspace.englishtutor.data.Conversation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** The date headings of the list, newest first. */
enum class PastGroup { Today, ThisWeek, Earlier }

/** When "now" is and where, so the dates read the way the learner's day went. */
class PastClock(
    val now: Instant,
    val zone: ZoneId,
    val locale: Locale = Locale.getDefault(),
)

/** A conversation younger than this many days (and not today) belongs to "This week". */
private const val WEEK_DAYS = 6L

private fun dayOf(
    at: Instant,
    zone: ZoneId,
): LocalDate = at.atZone(zone).toLocalDate()

private fun daysAgo(
    at: Instant,
    clock: PastClock,
): Long = dayOf(clock.now, clock.zone).toEpochDay() - dayOf(at, clock.zone).toEpochDay()

fun groupOf(
    at: Instant?,
    clock: PastClock,
): PastGroup {
    if (at == null) return PastGroup.Earlier
    val days = daysAgo(at, clock)
    return when {
        days <= 0 -> PastGroup.Today
        days <= WEEK_DAYS -> PastGroup.ThisWeek
        else -> PastGroup.Earlier
    }
}

/** Keeps the server's order (newest first) inside each group and leaves empty groups out. */
fun groupConversations(
    items: List<Conversation>,
    clock: PastClock,
): List<Pair<PastGroup, List<Conversation>>> {
    val byGroup = items.groupBy { groupOf(it.startedAt, clock) }
    return PastGroup.entries.mapNotNull { group -> byGroup[group]?.let { group to it } }
}

/**
 * "Today", "Yesterday", the short weekday inside the week ("Mon") and the day and month before that ("12 Dec").
 * Null when the server sent no readable time.
 */
fun dayLabel(
    at: Instant?,
    clock: PastClock,
    today: String,
    yesterday: String,
): String? {
    if (at == null) return null
    val days = daysAgo(at, clock)
    val date = dayOf(at, clock.zone)
    return when {
        days <= 0 -> today
        days == 1L -> yesterday
        days <= WEEK_DAYS -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, clock.locale)
        else -> DateTimeFormatter.ofPattern("d MMM", clock.locale).format(date)
    }
}

/** Whole minutes for a row; a talk that lasted at all never reads as 0. */
fun wholeMinutes(minutes: Float): Int = minutes.roundToInt().coerceAtLeast(1)

/** The learner's share as a 0 to 1 fraction for the bar; null when nothing was spoken. */
fun shareOf(conversation: Conversation): Float? = conversation.learnerShare?.coerceIn(0, 100)?.div(100f)
