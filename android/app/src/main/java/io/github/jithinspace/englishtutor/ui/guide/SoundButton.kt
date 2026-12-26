package io.github.jithinspace.englishtutor.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R

/** At large text (200%) the button moves under the title, so the title keeps its width. */
@Composable
fun soundBelowTitle(): Boolean = LocalConfiguration.current.fontScale > LARGE_TEXT_SCALE

private const val LARGE_TEXT_SCALE = 1.3f
private val TouchHeight = 48.dp
private val PillHeight = 32.dp
private val IconSize = 16.dp
private val WordSize = 13.sp

/**
 * The Sound button on Home, Summary, Progress and Settings: one place, one look, one word ("Sound on" or "Sound off").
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
                .height(TouchHeight)
                .clickable(role = Role.Button, onClickLabel = tapLabel) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    model.toggle(page, lines)
                }.clearAndSetSemantics {
                    contentDescription = word
                    role = Role.Button
                },
    ) {
        SoundPill(on, word)
    }
}

/**
 * The pill (Arjun, 26 Dec): 32 dp high, 16 dp speaker, the word in 13 sp ExtraBold. On is a filled pill in the text
 * colour with the page colour for icon and word; off has no fill, a 2 dp grey edge, a crossed speaker and a grey word,
 * so the two read differently even in grey scale. The light theme swaps the colours because both come from the theme.
 */
@Composable
private fun SoundPill(
    on: Boolean,
    word: String,
) {
    val shape = RoundedCornerShape(PillHeight / 2)
    val scheme = MaterialTheme.colorScheme
    val ink = if (on) scheme.background else scheme.onSurfaceVariant
    val fill = if (on) scheme.onSurface else Color.Transparent
    val edge = if (on) scheme.onSurface else scheme.outline
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .height(PillHeight)
                .background(fill, shape)
                .border(BorderStroke(2.dp, edge), shape)
                .padding(horizontal = 12.dp),
    ) {
        Icon(
            painterResource(if (on) R.drawable.ic_speaker_high else R.drawable.ic_speaker_off),
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(IconSize),
        )
        Text(
            word,
            style = MaterialTheme.typography.labelLarge,
            fontSize = WordSize,
            fontWeight = FontWeight.ExtraBold,
            color = ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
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
