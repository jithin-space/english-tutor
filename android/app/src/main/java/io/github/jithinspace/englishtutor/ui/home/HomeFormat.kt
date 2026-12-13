package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.data.PracticeStats
import kotlin.math.roundToInt

/** Whole minutes practised in the last 7 days, rounded to the nearest minute; never negative. */
internal fun weekMinutes(stats: PracticeStats): Int = stats.minutesLast7.coerceAtLeast(0.0).roundToInt()

/** True when the learner has no streak and nothing practised this week: Home then shows "Start your streak". */
internal fun isNewLearner(stats: PracticeStats): Boolean =
    stats.currentStreakDays == 0 && stats.practiceDaysLast7 == 0 && stats.totalSessions == 0
