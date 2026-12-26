package io.github.jithinspace.englishtutor.ui.conversation

/** One word of a sentence, and whether it is not in the other sentence. */
data class DiffWord(
    val text: String,
    val changed: Boolean,
)

/** Both sentences of a correction with the words that differ marked. Nothing is marked when none differ. */
data class WordDiff(
    val said: List<DiffWord>,
    val better: List<DiffWord>,
)

private fun String.key() = lowercase().trim { !it.isLetterOrDigit() && it != '\'' }

/** A simple word diff: the longest run of words both sentences share stays plain, the rest is marked. */
fun wordDiff(
    example: String,
    fix: String,
): WordDiff {
    val a = example.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val b = fix.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    // Longest common subsequence table, from the end.
    val table = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.indices.reversed()) {
        for (j in b.indices.reversed()) {
            table[i][j] =
                if (a[i].key() == b[j].key()) table[i + 1][j + 1] + 1 else maxOf(table[i + 1][j], table[i][j + 1])
        }
    }
    val keptA = BooleanArray(a.size)
    val keptB = BooleanArray(b.size)
    var i = 0
    var j = 0
    while (i < a.size && j < b.size) {
        when {
            a[i].key() == b[j].key() -> {
                keptA[i++] = true
                keptB[j++] = true
            }
            table[i + 1][j] >= table[i][j + 1] -> i++
            else -> j++
        }
    }
    return WordDiff(
        said = a.mapIndexed { index, word -> DiffWord(word, !keptA[index]) },
        better = b.mapIndexed { index, word -> DiffWord(word, !keptB[index]) },
    )
}

/** What a word of one merged sentence is: unchanged, a wrong word (struck through) or a right one (bold). */
enum class InlineKind { Same, Wrong, Right }

data class InlineWord(
    val text: String,
    val kind: InlineKind,
)

/**
 * The learner's sentence and the better one in one line: shared words once, a changed word of the first sentence
 * struck through, then the word that replaces it in bold ("I go went to the market").
 */
fun inlineDiff(diff: WordDiff): List<InlineWord> {
    val result = mutableListOf<InlineWord>()
    var i = 0
    var j = 0
    while (i < diff.said.size || j < diff.better.size) {
        when {
            i < diff.said.size && diff.said[i].changed ->
                result += InlineWord(diff.said[i++].text, InlineKind.Wrong)
            j < diff.better.size && diff.better[j].changed ->
                result += InlineWord(diff.better[j++].text, InlineKind.Right)
            i < diff.said.size -> {
                result += InlineWord(diff.said[i++].text, InlineKind.Same)
                j++
            }
            else -> result += InlineWord(diff.better[j++].text, InlineKind.Same)
        }
    }
    return result
}

private const val FEW_WORDS = 4

/** True when the two sentences differ in more than a few words: then both are shown, one under the other. */
fun differsALot(diff: WordDiff): Boolean =
    maxOf(diff.said.count { it.changed }, diff.better.count { it.changed }) > FEW_WORDS
