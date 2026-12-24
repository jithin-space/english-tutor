package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.WordTime

/**
 * The sentence Lily is saying right now (#292), with the time of each word when the server sent them. The words of
 * [text] and of [times] must line up one to one for the word-by-word tint ([byWord]); otherwise the whole sentence is
 * tinted (the fallback).
 */
data class SayingSentence(
    val text: String,
    val times: List<WordTime> = emptyList(),
) {
    val words: List<String> = text.trim().split(Spaces).filter { it.isNotEmpty() }

    val byWord: Boolean get() = times.isNotEmpty() && times.size == words.size

    /** The index of the word being said at [positionMs] into the sentence's sound; -1 before the first one starts. */
    fun current(positionMs: Int): Int = if (byWord) times.indexOfLast { it.startMs <= positionMs } else -1

    private companion object {
        val Spaces = Regex("\\s+")
    }
}

/**
 * "Listen first" (#256): Lily's newest words stay hidden while she speaks until the learner taps "Show words" (for
 * that reply only). Never hidden once she has finished, so the learner can read before answering.
 */
internal fun hidesReply(
    listenFirst: Boolean,
    speaking: Boolean,
    revealed: Boolean,
): Boolean = listenFirst && speaking && !revealed
