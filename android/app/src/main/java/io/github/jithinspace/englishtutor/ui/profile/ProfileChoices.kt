package io.github.jithinspace.englishtutor.ui.profile

import androidx.annotation.StringRes
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.welcome.Goal
import io.github.jithinspace.englishtutor.ui.welcome.WorkField

/** The first languages offered; anything else is typed under "Other". [value] is what the server keeps. */
enum class FirstLanguage(
    @StringRes val label: Int,
    val value: String,
) {
    Malayalam(R.string.language_malayalam, "Malayalam"),
    Hindi(R.string.language_hindi, "Hindi"),
    Tamil(R.string.language_tamil, "Tamil"),
    Telugu(R.string.language_telugu, "Telugu"),
    Kannada(R.string.language_kannada, "Kannada"),
    Bengali(R.string.language_bengali, "Bengali"),
    Marathi(R.string.language_marathi, "Marathi"),
}

/** The interests offered; anything else is typed under "Other". [value] is what the server keeps. */
enum class Interest(
    @StringRes val label: Int,
    val value: String,
) {
    Cooking(R.string.interest_cooking, "Cooking"),
    Sports(R.string.interest_sports, "Sports"),
    Travel(R.string.interest_travel, "Travel"),
    Music(R.string.interest_music, "Music"),
    Movies(R.string.interest_movies, "Movies"),
    Technology(R.string.interest_technology, "Technology"),
    Reading(R.string.interest_reading, "Reading"),
}

/** What a list of several choices holds: the ticked ones, and the words typed under "Other" (blank: no Other). */
data class Many<T>(
    val chosen: List<T> = emptyList(),
    val other: String = "",
    val otherOpen: Boolean = false,
)

/** What a list of one choice holds: the ticked one, or the words typed under "Something else"/"Other". */
data class One<T>(
    val chosen: T? = null,
    val other: String = "",
    val otherOpen: Boolean = false,
)

private fun words(text: String): List<String> = text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

/**
 * Reads a saved list of words. A word that matches an option (ignoring case) ticks it; every other word is kept, in
 * order, as the "Other" text, so nothing the learner typed before is lost.
 */
internal fun <T> readMany(
    text: String,
    options: List<T>,
    valueOf: (T) -> String,
): Many<T> {
    val found = mutableListOf<T>()
    val rest = mutableListOf<String>()
    words(text).forEach { word ->
        val match = options.firstOrNull { valueOf(it).equals(word, ignoreCase = true) }
        if (match == null) {
            rest += word
        } else if (match !in found) {
            found += match
        }
    }
    return Many(found, rest.joinToString(", "), otherOpen = rest.isNotEmpty())
}

/** The words to keep for [answer]: the ticked options in list order, then the typed "Other" words. */
internal fun <T> writeMany(
    answer: Many<T>,
    options: List<T>,
    valueOf: (T) -> String,
): String {
    val ticked = options.filter { it in answer.chosen }.map(valueOf)
    val other = if (answer.otherOpen) listOf(answer.other.trim()).filter { it.isNotEmpty() } else emptyList()
    return (ticked + other).joinToString(", ")
}

/** Reads one saved word: an option when it matches, otherwise "Something else" with the old words filled in. */
internal fun <T> readOne(
    text: String,
    options: List<T>,
    valueOf: (T) -> String,
): One<T> {
    val word = text.trim()
    if (word.isEmpty()) return One()
    val match = options.firstOrNull { valueOf(it).equals(word, ignoreCase = true) }
    return if (match != null) One(chosen = match) else One(other = word, otherOpen = true)
}

internal fun <T> writeOne(
    answer: One<T>,
    valueOf: (T) -> String,
): String =
    when {
        answer.otherOpen -> answer.other.trim()
        answer.chosen != null -> valueOf(answer.chosen)
        else -> ""
    }

internal val GOAL_OPTIONS: List<Goal> = Goal.entries.filter { it != Goal.Other }
internal val WORK_OPTIONS: List<WorkField> = WorkField.entries
internal val LANGUAGE_OPTIONS: List<FirstLanguage> = FirstLanguage.entries
internal val INTEREST_OPTIONS: List<Interest> = Interest.entries

internal const val MAX_GOALS_PICKED = 3
