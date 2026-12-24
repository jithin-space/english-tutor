package io.github.jithinspace.englishtutor.journey

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule

/**
 * What the learner can read on the screen right now, one line per text or description. It does not wait for the app to
 * be idle (a spinner that never stops would make that wait fail), so it also works when a journey step has timed out.
 */
internal fun ComposeTestRule.screenText(): String {
    val lines = mutableListOf<String>()
    onAllNodes(isRoot()).fetchSemanticsNodes().forEach { collect(it, lines) }
    return lines.joinToString("\n").ifBlank { "(nothing on screen)" }
}

/** True when some text on the screen contains [text]. */
internal fun ComposeTestRule.shows(text: String): Boolean =
    onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

private fun collect(
    node: SemanticsNode,
    lines: MutableList<String>,
) {
    node.config
        .getOrNull(SemanticsProperties.Text)
        ?.joinToString(" ") { it.text }
        ?.let { lines += it }
    node.config
        .getOrNull(SemanticsProperties.ContentDescription)
        ?.joinToString(" ")
        ?.let { lines += "[$it]" }
    node.children.forEach { collect(it, lines) }
}
