package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.compositionLocalOf
import kotlin.math.roundToInt

private const val PAUSE_AFTER_HAND_MILLIS = 3_000L
private const val SCROLL_MILLIS = 250
private const val THIRD = 3f

/**
 * Keeps the part Lily is reading in view. A touch or a scroll by hand never stops her: it only pauses this
 * automatic scrolling, which starts again when she moves to the next part at least 3 seconds after the last hand
 * scroll (or at once if that part is already fully in view, which needs no scrolling).
 */
internal class PageFollow(
    private val scroll: ScrollState,
    private val viewportTop: () -> Float,
    private val viewportHeight: () -> Int,
    private val reduceMotion: () -> Boolean,
    private val now: () -> Long = ::monotonicMillis,
) {
    private var lastHandScroll = Long.MIN_VALUE / 2

    fun handScrolled() {
        lastHandScroll = now()
    }

    /** Scrolls so the part (its top in the window and its height) is fully visible, about a third from the top. */
    suspend fun reveal(
        partTop: Float,
        partHeight: Int,
    ) {
        if (now() - lastHandScroll < PAUSE_AFTER_HAND_MILLIS) return
        val view = viewportHeight()
        val relative = partTop - viewportTop()
        if (relative >= 0f && relative + partHeight <= view) return
        val target = (scroll.value + relative - view / THIRD).roundToInt().coerceIn(0, scroll.maxValue)
        if (reduceMotion()) scroll.scrollTo(target) else scroll.animateScrollTo(target, tween(SCROLL_MILLIS))
    }
}

/** Provided by the screen's scroll area; null where nothing follows the voice. */
internal val LocalPageFollow = compositionLocalOf<PageFollow?> { null }
