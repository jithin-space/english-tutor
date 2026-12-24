package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryPart

/** What Lily is saying on the Summary right now: the part of the page it is about, and the button she points to. */
internal data class SpokenNow(
    val part: SummaryPart? = null,
    val action: SummaryAction? = null,
)
