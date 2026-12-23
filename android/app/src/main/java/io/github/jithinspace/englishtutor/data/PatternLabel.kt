package io.github.jithinspace.englishtutor.data

private val KnownLabels =
    mapOf(
        "articles" to "Articles",
        "past_tense" to "Past tense",
        "other_tenses" to "Other tenses",
        "subject_verb_agreement" to "Verb agreement",
        "question_word_order" to "Question word order",
        "word_order" to "Word order",
        "word_choice" to "Word choice",
        "prepositions" to "Prepositions",
        "plurals_and_countability" to "Plurals and countability",
        "pronouns" to "Pronouns",
        "missing_words" to "Missing words",
        "pronunciation" to "Pronunciation",
        "other" to "Other",
    )

/**
 * A plain name for an error category the server sends as a code ("question_word_order"). A category the app does
 * not know becomes its code with spaces and a capital ("some_new_thing" is "Some new thing"); text that is already
 * a name is kept as it is.
 */
fun patternLabel(raw: String): String {
    val code = raw.trim()
    KnownLabels[code.lowercase()]?.let { return it }
    if (code.isEmpty() || ' ' in code) return code
    val words =
        code
            .lowercase()
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
    return words.replaceFirstChar { it.uppercase() }
}
