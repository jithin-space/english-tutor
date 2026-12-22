package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SessionSummary
import kotlin.math.roundToInt

private const val PERCENT = 100

/** The learner's share of the talking as a whole percent, from 0 to 100. */
fun SessionSummary.sharePercent(): Int = (learnerWordShare.coerceIn(0f, 1f) * PERCENT).roundToInt()

/** The first [max] items, or all of them once the learner expanded the list. */
fun <T> List<T>.shown(
    max: Int,
    expanded: Boolean,
): List<T> = if (expanded) this else take(max)
