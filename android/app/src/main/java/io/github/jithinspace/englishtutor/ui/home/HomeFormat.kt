package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.PracticeStats
import kotlin.math.roundToInt

/** Whole minutes practised in the last 7 days, rounded to the nearest minute; never negative. */
internal fun weekMinutes(stats: PracticeStats): Int = stats.minutesLast7.coerceAtLeast(0.0).roundToInt()

/** True when there is no running streak: Home then shows "Start a new streak" and no green, not "0-day streak". */
internal fun hasNoStreak(stats: PracticeStats): Boolean = stats.currentStreakDays == 0
