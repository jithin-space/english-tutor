package io.github.jithinspace.englishtutor.ui.conversation

private val SentenceEnd = Regex("""[.!?]["')\]]?\s+""")

/**
 * Splits a reply into what comes before its last sentence and the last sentence itself, which is usually the
 * question. A one-sentence reply has nothing before it.
 */
internal fun splitReply(text: String): Pair<String, String> {
    val body = text.trim()
    val end = SentenceEnd.findAll(body).lastOrNull() ?: return "" to body
    val lead = body.substring(0, end.range.last + 1).trim()
    val last = body.substring(end.range.last + 1).trim()
    return if (last.isEmpty()) "" to body else lead to last
}
