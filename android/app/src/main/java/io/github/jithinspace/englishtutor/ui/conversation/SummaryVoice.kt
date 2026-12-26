package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryLine
import io.github.jithinspace.englishtutor.data.SummaryPart
import io.github.jithinspace.englishtutor.ui.guide.PageVoiceViewModel

private val MARK_BLEED = 12.dp
private val MARK_PAD = 4.dp
private val MARK_BAR = 3.dp
private val MARK_RADIUS = 8.dp

/** The one line Lily reads on the Summary: the headline of how it went. Everything else is read with the button. */
internal val SessionSummary.shownLines: List<SummaryLine>
    get() =
        listOfNotNull(spoken.firstOrNull { it.part == SummaryPart.HowItWent } ?: spoken.firstOrNull { it.part == null })

/**
 * Lily reads what the Summary shows (#299) when the page opens, in order, with the part of the page marked while she
 * says it and the button lit after a line that points to one. She never starts anything: the learner taps. She stops
 * when the sound is turned off, the page is left or the app goes to the background; with her voice off, or nothing to
 * say, it is silent. A touch or a scroll by hand does not stop her.
 */
@Composable
internal fun rememberSpokenSummary(
    summary: SessionSummary?,
    sessionId: String?,
    model: PageVoiceViewModel = hiltViewModel(),
): SpokenNow {
    val say by model.state.collectAsStateWithLifecycle()
    val lines = summary?.shownLines.orEmpty()
    val texts = lines.map { it.text }
    LaunchedEffect(sessionId, texts) {
        if (texts.isNotEmpty()) model.linesOpened("summary:$sessionId", texts)
    }
    DisposableEffect(Unit) { onDispose { model.stop("page left", onlyPage = "summary:$sessionId") } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stop("app in background") }
    val line = if (say.speaking) say.index?.let { lines.getOrNull(it) } else null
    // The button stays lit after her line is over, until the learner leaves.
    var lit by remember(sessionId) { mutableStateOf<SummaryAction?>(null) }
    LaunchedEffect(line) { line?.action?.let { lit = it } }
    return SpokenNow(line?.part, lit)
}

/**
 * A part of the Summary that Lily can talk about: a light tint with a 3 dp bar at the left (neutral, not rose) while
 * she reads it, and the page scrolls so it is fully in view, about a third from the top.
 */
@Composable
internal fun SpokenPart(
    part: SummaryPart,
    now: SpokenNow,
    content: @Composable () -> Unit,
) {
    val follow = LocalPageFollow.current
    val lit = now.part == part
    var top by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(lit) { if (lit) follow?.reveal(top, height) }
    val tint = MaterialTheme.colorScheme.surfaceVariant
    val bar = MaterialTheme.colorScheme.onSurface
    Box(
        modifier =
            Modifier
                .onGloballyPositioned {
                    top = it.positionInRoot().y
                    height = it.size.height
                }.drawBehind { if (lit) drawMark(tint, bar) },
    ) {
        content()
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMark(
    tint: androidx.compose.ui.graphics.Color,
    bar: androidx.compose.ui.graphics.Color,
) {
    val bleed = MARK_BLEED.toPx()
    val pad = MARK_PAD.toPx()
    val tall = size.height + 2 * pad
    drawRoundRect(tint, Offset(-bleed, -pad), Size(size.width + 2 * bleed, tall), CornerRadius(MARK_RADIUS.toPx()))
    drawRect(bar, Offset(-bleed, -pad), Size(MARK_BAR.toPx(), tall))
}
