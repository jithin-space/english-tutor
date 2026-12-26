package io.github.jithinspace.englishtutor.ui.conversation

private const val WHOLE_SESSION_SHARE = 0.8
private const val MS_PER_MINUTE_F = 60_000.0

/** How many words a line holds: the one way words are counted in the app. */
internal fun countWords(text: String): Int = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

/**
 * The words the learner said in this talk, counted from their own lines; null when the app does not have every turn
 * of the talk (a talk that continues an earlier one), so no figure is shown rather than a wrong one.
 */
internal val ConversationUiState.learnerWords: Int?
    get() =
        if (resumed) {
            null
        } else {
            messages.filterIsInstance<ChatMessage.Learner>().sumOf { countWords(it.transcript) }
        }

/** The kind words on the page that waits for the summary, by rule (never by the quality of the speech). */
internal enum class Praise { None, WholeSession, WellDone, Short }

internal fun praiseOf(state: ConversationUiState): Praise {
    val total = state.totalMinutes
    val elapsed = state.frozenElapsedMillis
    return when {
        state.learnerTurns == 0 -> Praise.None
        state.learnerTurns >= MIN_TURNS_THAT_COUNT &&
            total != null &&
            elapsed != null &&
            elapsed >= WHOLE_SESSION_SHARE * total * MS_PER_MINUTE_F -> Praise.WholeSession
        state.learnerTurns >= MIN_TURNS_THAT_COUNT -> Praise.WellDone
        else -> Praise.Short
    }
}
