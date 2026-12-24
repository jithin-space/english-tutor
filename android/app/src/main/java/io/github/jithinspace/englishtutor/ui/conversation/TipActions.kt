package io.github.jithinspace.englishtutor.ui.conversation

/** What the Summary needs to answer the wording tip: the answer so far and what the two buttons do. */
internal class TipActions(
    val answer: TipAnswer?,
    val problem: Boolean,
    val onNotForMe: (String) -> Unit,
    val onPractise: (String) -> Unit,
)
