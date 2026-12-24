package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Page padding and the spacing steps of the alignment rules (join-flow spec 8): 4 / 8 / 12 / 16 / 24 and 32 for the
 * rare big gap. [footer] is how far a bottom main button sits above the system bar, on every screen. [backStart] is the
 * start padding of a Back row: its 48 dp target begins 12 dp in, so the arrow glyph sits on the 24 dp page margin.
 */
object Spacing {
    val page = 24.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val footer = 26.dp
    val backStart = 12.dp
}
