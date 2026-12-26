package io.github.jithinspace.englishtutor.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R

private val TouchSize = 48.dp
private val ButtonSize = 32.dp
private val IconSize = 18.dp

/**
 * The Sound button on Home, Summary, Progress and Settings: one place, one look, a round icon (no words on screen;
 * "Sound on" or "Sound off" is the TalkBack label).
 * A tap ALWAYS switches the one remembered setting; touching the page only stops her. On a silent phone or with
 * TalkBack it still says "Sound on" and nothing plays. [lines] is what the page reads when it opens (empty: nothing to
 * read yet); [autoRead] false (Settings) reads only after a tap that turns sound on; [ownsReading]: the page reads by
 * itself (the Summary), so the button only shows the state and answers a tap. She stops when the page is left.
 */
@Composable
fun SoundButton(
    page: String,
    lines: List<String>,
    modifier: Modifier = Modifier,
    autoRead: Boolean = true,
    ownsReading: Boolean = false,
    model: PageVoiceViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(page, lines, autoRead) {
        if (ownsReading) return@LaunchedEffect
        if (lines.isNotEmpty() &&
            autoRead
        ) {
            model.linesOpened(page, lines)
        } else {
            model.stop("page has nothing to read", onlyPage = page)
        }
    }
    DisposableEffect(Unit) { onDispose { model.stop("page left", onlyPage = page) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.stop("app in background") }
    val on = state.enabled
    val word = stringResource(if (on) R.string.sound_on else R.string.sound_off)
    val tapLabel = stringResource(if (on) R.string.sound_turn_off else R.string.sound_turn_on)
    val haptic = LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(TouchSize)
                .clickable(role = Role.Button, onClickLabel = tapLabel) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.toggle(page, lines)
                }.clearAndSetSemantics {
                    contentDescription = word
                    role = Role.Button
                },
    ) {
        SoundPill(on)
    }
}

/**
 * The button (Jithin, 26 Dec: "the icon itself is meaningful", so no words on screen): a 32 dp round button with a
 * 16 dp speaker. On is filled in the text colour with the page colour for the icon; off has no fill, a 2 dp edge and
 * a crossed speaker, so the two read differently even in grey scale. Both colours come from the theme, so the light
 * theme swaps them. The words "Sound on" and "Sound off" are the TalkBack label.
 */
@Composable
private fun SoundPill(on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (on) scheme.background else scheme.onSurfaceVariant
    val fill = if (on) scheme.onSurface else Color.Transparent
    val edge = if (on) scheme.onSurface else scheme.outline
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(ButtonSize)
                .background(fill, CircleShape)
                .border(BorderStroke(2.dp, edge), CircleShape),
    ) {
        Icon(
            painterResource(if (on) R.drawable.ic_speaker_high else R.drawable.ic_speaker_off),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(IconSize),
        )
    }
}

/** Any scroll silences her at once (spec: any touch, scroll or leaving stops her). */
@Composable
fun SilenceWhileScrolling(
    scroll: ScrollState,
    model: PageVoiceViewModel = hiltViewModel(),
) {
    LaunchedEffect(scroll.isScrollInProgress) {
        if (scroll.isScrollInProgress) model.stop("scrolling")
    }
}
