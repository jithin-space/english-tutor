package io.github.jithinspace.englishtutor.ui.welcome

/** What is wrong with a name the learner typed, if anything (join-flow spec 10b). */
enum class NameProblem {
    /** Digits, symbols or emoji: they cannot be spoken. */
    NotLetters,

    /** More than [MAX_NAME_LENGTH] characters. */
    TooLong,
}

/** The longest name the learner can type. */
const val MAX_NAME_LENGTH = 40

/**
 * Checks a name: letters of any script (with their accents and marks), spaces, a hyphen, an apostrophe and a full
 * stop (for initials, "A. R. Rahman"); at least one letter; 1 to [MAX_NAME_LENGTH] characters. An empty name has no
 * problem to show, it just keeps Continue off ([isValidName]). The name is kept as typed.
 */
fun nameProblem(name: String): NameProblem? =
    when {
        name.length > MAX_NAME_LENGTH -> NameProblem.TooLong
        name.any { !it.isLetter() && !it.isNameMark() && it !in NAME_PUNCTUATION } -> NameProblem.NotLetters
        else -> null
    }

fun isValidName(name: String): Boolean = name.trim().any { it.isLetter() } && nameProblem(name) == null

/** Combining marks and vowel signs of scripts like Malayalam or Hindi are part of a name, but are not "letters". */
private fun Char.isNameMark(): Boolean =
    when (Character.getType(this).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
        else -> false
    }

private const val NAME_PUNCTUATION = " -'.\u2019"
