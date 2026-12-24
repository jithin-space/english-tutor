package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.ui.components.LilyMouth

private const val EDGE_SHARE = 0.2f
private const val SMILE_AFTER_SENTENCE_MS = 350
private const val MIN_OPEN_WORD_MS = 90

/**
 * Lily's mouth from the word times (#287): closed in the pauses between words, half open at the start and end of a
 * word, and in the middle a shape from the word's first vowel ("oo" for o, u, w; "ee" for e and i; "ah" otherwise).
 * A short smile follows the last word of the sentence. Approximate, not true lip-sync: the server's phoneme track
 * (`mouth`) would replace it. Null when the sentence has no word-by-word times, so the loudness mouth takes over.
 */
internal fun wordMouth(
    saying: SayingSentence,
    positionMs: Int,
): LilyMouth? {
    if (!saying.byWord) return null
    val index = saying.times.indexOfLast { it.startMs <= positionMs }
    if (index < 0) return LilyMouth.Closed
    val time = saying.times[index]
    if (positionMs > time.endMs) {
        val last = index == saying.times.lastIndex
        return if (last && positionMs - time.endMs <= SMILE_AFTER_SENTENCE_MS) LilyMouth.Ee else LilyMouth.Closed
    }
    val length = (time.endMs - time.startMs).coerceAtLeast(MIN_OPEN_WORD_MS)
    val into = (positionMs - time.startMs).toFloat() / length
    return if (into < EDGE_SHARE || into > 1f - EDGE_SHARE) LilyMouth.Half else shapeOf(saying.words[index])
}

private fun shapeOf(word: String): LilyMouth =
    when (word.lowercase().firstOrNull { it in "aeiouw" }) {
        'o', 'u', 'w' -> LilyMouth.Oo
        'e', 'i' -> LilyMouth.Ee
        else -> LilyMouth.Ah
    }
