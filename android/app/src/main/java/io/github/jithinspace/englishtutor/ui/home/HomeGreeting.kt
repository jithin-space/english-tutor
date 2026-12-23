package io.github.jithinspace.englishtutor.ui.home

import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R

private val MORNING = 4..11
private val AFTERNOON = 12..16

/** Picks the greeting for an hour of the day (0-23) on the phone's own clock. */
@StringRes
internal fun greetingRes(hour: Int): Int =
    when (hour) {
        in MORNING -> R.string.home_greeting_morning
        in AFTERNOON -> R.string.home_greeting_afternoon
        else -> R.string.home_greeting_evening
    }

/** The greeting that goes before the learner's name ("Good evening, Asha"). */
@StringRes
internal fun greetingNamedRes(hour: Int): Int =
    when (hour) {
        in MORNING -> R.string.home_greeting_morning_named
        in AFTERNOON -> R.string.home_greeting_afternoon_named
        else -> R.string.home_greeting_evening_named
    }
