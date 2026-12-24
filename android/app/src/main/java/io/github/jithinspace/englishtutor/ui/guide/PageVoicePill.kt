package io.github.jithinspace.englishtutor.ui.guide

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R

private val TouchHeight = 48.dp

/**
 * Lily's speaker on Home, Summary, Progress and Settings (#300): one sentence for the [page], read once when it opens
 * while her voice is on (the one "Lily speaks" setting). Tapping while she speaks stops her; tapping otherwise mutes
 * (remembered everywhere) or turns her on and reads. [text] null means nothing to say yet; [autoRead] false (Settings)
 * reads only on a tap. She stops when the page is left or the app goes to the background. [ownsReading]: the page reads
 * by itself (the Summary's two lines), so the pill only shows the state and answers a tap.
 */
@Composable
fun PageVoicePill(
    page: String,
    text: String?,
    modifier: Modifier = Modifier,
    autoRead: Boolean = true,
    ownsReading: Boolean = false,
    model: PageVoiceViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(page, text, autoRead) {
        if (ownsReading) return@LaunchedEffect
        if (text != null && autoRead) model.pageOpened(page, text) else model.stop()
    }
    DisposableEffect(Unit) { onDispose { model.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stop() }
    val label =
        stringResource(
            when {
                state.speaking -> R.string.guide_pill_speaking
                state.enabled -> R.string.guide_pill_on
                else -> R.string.guide_pill_off
            },
        )
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(TouchHeight)
                .clickable(role = Role.Button, enabled = text != null) { model.toggle(page, text.orEmpty()) }
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                },
    ) {
        PillBody(on = state.enabled, speaking = state.speaking)
        if (state.showMuteHint) MuteHint()
    }
}

/** "Tap to mute", once, under the speaker the first time she speaks; it fades by itself after five seconds. */
@Composable
private fun MuteHint() {
    val offset = with(LocalDensity.current) { IntOffset(0, HINT_OFFSET.roundToPx()) }
    Popup(alignment = Alignment.BottomEnd, offset = offset) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
        ) {
            Text(
                stringResource(R.string.guide_mute_hint),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private val HINT_OFFSET = 36.dp

/** Any scroll silences her at once (spec: any touch, scroll or leaving stops her). */
@Composable
fun SilenceWhileScrolling(
    scroll: ScrollState,
    model: PageVoiceViewModel = hiltViewModel(),
) {
    LaunchedEffect(scroll.isScrollInProgress) {
        if (scroll.isScrollInProgress) model.stop()
    }
}
