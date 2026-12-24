package io.github.jithinspace.englishtutor.ui.home

/** What the two ways to Past conversations on Home do: Details on the Continue card, and the link under the card. */
internal class PastLinks(
    val onDetails: () -> Unit,
    val onOpenPast: () -> Unit,
)
