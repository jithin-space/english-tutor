package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.data.SessionSummary
import io.github.jithinspace.englishtutor.data.SummaryAction
import io.github.jithinspace.englishtutor.data.SummaryPart
import io.github.jithinspace.englishtutor.ui.guide.PageVoiceViewModel

/**
 * Lily reads the Summary's one or two lines (#299) when the page opens, in order, with the part of the page lit while
 * she says it and the button lit after a line that points to one. She never starts anything: the learner taps. She
 * stops when the page is left or the app goes to the background; with her voice off, or nothing to say, it is silent.
 */
@Composable
internal fun rememberSpokenSummary(
    summary: SessionSummary?,
    sessionId: String?,
    model: PageVoiceViewModel = hiltViewModel(),
): SpokenNow {
    val say by model.state.collectAsStateWithLifecycle()
    val texts = summary?.spoken?.map { it.text }.orEmpty()
    LaunchedEffect(sessionId, texts) {
        if (texts.isNotEmpty()) model.linesOpened("summary:$sessionId", texts)
    }
    DisposableEffect(Unit) { onDispose { model.stop("page left", onlyPage = "summary:$sessionId") } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stop("app in background") }
    val line = if (say.speaking) say.index?.let { summary?.spoken?.getOrNull(it) } else null
    // The button stays lit after her line is over, until the learner leaves.
    var lit by remember(sessionId) { mutableStateOf<SummaryAction?>(null) }
    LaunchedEffect(line) { line?.action?.let { lit = it } }
    return SpokenNow(line?.part, lit)
}

/** A part of the Summary that Lily can talk about: scrolled into view and softly lit while she does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpokenPart(
    part: SummaryPart,
    now: SpokenNow,
    content: @Composable () -> Unit,
) {
    val requester = remember { BringIntoViewRequester() }
    val lit = now.part == part
    LaunchedEffect(lit) { if (lit) requester.bringIntoView() }
    Box(
        modifier =
            Modifier
                .bringIntoViewRequester(requester)
                .clip(RoundedCornerShape(12.dp))
                .background(if (lit) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent),
    ) {
        content()
    }
}

/** A finger on the page stops Lily at once, without taking the touch from anything underneath. */
internal fun Modifier.stopsLilyOnTouch(stop: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            stop()
        }
    }
