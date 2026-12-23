package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.settings.TalkMode
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.CancellationException

private val ButtonSize = 72.dp
private const val RING_DP = 1.5f
private const val RING_LISTENING_DP = 2.5f
private const val REST_PETAL_ALPHA = 0.2f
private const val REST_PETAL_LENGTH = 0.55f
private const val ARC_MS = 2200
private const val ARC_SWEEP = 100f
private const val UNITS = 100f
private const val PETAL_OPEN_DEGREES = 12f

/**
 * The Lilibo talk button: a 140 dp circle with a drawn bud. Fixed states, no morphing: idle is a mic with petals,
 * listening opens the petals wider, thinking adds a slow arc on the ring, speaking is the bud alone.
 *
 * A press shorter than [TAP_MAX_MILLIS] is a tap: [onTapStart] runs after [onPress] and the recording stays on until
 * the next tap calls [onRelease]. A longer press is a hold: letting go calls [onRelease], and ending the press more
 * than [SLIDE_CANCEL_DP] away from where it began calls [onCancel] instead. TalkBack cannot hold a press, so a double
 * tap starts the recording (tap mode) and the next double tap sends it.
 */
@Composable
fun TalkButton(
    state: OrbState,
    tapMode: Boolean,
    enabled: Boolean,
    talkMode: TalkMode = TalkMode.Both,
    onPress: () -> Unit,
    onTapStart: () -> Unit,
    onRelease: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gesture = TalkGesture(state, tapMode, enabled, talkMode, TalkActions(onPress, onTapStart, onRelease, onCancel))
    val current by rememberUpdatedState(gesture)
    val haptics = LocalHapticFeedback.current
    val colors =
        TalkColors(
            ink = MaterialTheme.colorScheme.onSurface,
            accent = MaterialTheme.colorScheme.primary,
            edge = MaterialTheme.colorScheme.outline,
            fill = MaterialTheme.colorScheme.background,
        )
    val reduceMotion = rememberReduceMotion()
    val sweep = if (state == OrbState.Thinking && !reduceMotion) rememberArcAngle() else 0f
    Canvas(
        modifier =
            modifier
                .size(ButtonSize)
                .talkSemantics(state, enabled, onPress, onTapStart, onRelease)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        runTalkGesture(current, SLIDE_CANCEL_DP.dp.toPx()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
    ) {
        drawTalkFace(state, colors, sweep, reduceMotion)
    }
}

/** What the button does for the current state; read fresh at the start of each gesture. */
private class TalkGesture(
    val state: OrbState,
    val tapMode: Boolean,
    val enabled: Boolean,
    val talkMode: TalkMode,
    val actions: TalkActions,
)

private class TalkActions(
    val onPress: () -> Unit,
    val onTapStart: () -> Unit,
    val onRelease: () -> Unit,
    val onCancel: () -> Unit,
)

private class TalkColors(
    val ink: Color,
    val accent: Color,
    val edge: Color,
    val fill: Color,
)

@Composable
private fun rememberArcAngle(): Float =
    rememberInfiniteTransition(label = "thinking")
        .animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(ARC_MS, easing = LinearEasing), RepeatMode.Restart),
            label = "arc",
        ).value

@Composable
private fun Modifier.talkSemantics(
    state: OrbState,
    enabled: Boolean,
    onPress: () -> Unit,
    onTapStart: () -> Unit,
    onRelease: () -> Unit,
): Modifier {
    val idle = stringResource(R.string.talk_semantics_idle)
    val listening = stringResource(R.string.talk_semantics_listening)
    val toggleLabel = stringResource(R.string.talkback_toggle_recording)
    return semantics {
        contentDescription = if (state == OrbState.Listening) listening else idle
        role = Role.Button
        if (!enabled) disabled()
        onClick(label = toggleLabel) {
            if (state == OrbState.Listening) {
                onRelease()
            } else {
                onPress()
                onTapStart()
            }
            true
        }
    }
}

/** One touch from first finger down to the end: tap, hold, slide away, or the second tap of tap mode. */
private suspend fun AwaitPointerEventScope.runTalkGesture(
    talk: TalkGesture,
    slidePx: Float,
    tick: () -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (!talk.enabled && talk.state != OrbState.Listening) return
    down.consume()
    if (talk.state == OrbState.Listening && talk.tapMode) {
        // The second tap of tap mode sends.
        trackPointer(down.id)
        talk.actions.onRelease()
        return
    }
    tick()
    talk.actions.onPress()
    val up =
        try {
            trackPointer(down.id)
        } catch (cancelled: CancellationException) {
            // The gesture was cut off (the screen went away): never leave the microphone on, never send.
            talk.actions.onCancel()
            throw cancelled
        }
    when {
        (up.position - down.position).getDistance() > slidePx -> {
            tick()
            talk.actions.onCancel()
        }
        talk.talkMode == TalkMode.Tap -> talk.actions.onTapStart()
        talk.talkMode == TalkMode.Hold -> talk.actions.onRelease()
        up.uptimeMillis - down.uptimeMillis < TAP_MAX_MILLIS -> talk.actions.onTapStart()
        else -> talk.actions.onRelease()
    }
}

/** Follows the pointer [id] until it is lifted; returns its last change. */
private suspend fun AwaitPointerEventScope.trackPointer(id: PointerId): PointerInputChange {
    var last: PointerInputChange
    do {
        val event = awaitPointerEvent(PointerEventPass.Main)
        last = event.changes.firstOrNull { it.id == id } ?: event.changes.first()
        last.consume()
    } while (last.pressed)
    return last
}

private fun DrawScope.drawTalkFace(
    state: OrbState,
    colors: TalkColors,
    sweep: Float,
    reduceMotion: Boolean,
) {
    val ink = colors.ink
    val accent = colors.accent
    val edge = colors.edge
    val fill = colors.fill
    val listening = state == OrbState.Listening
    val ring = (if (listening) RING_LISTENING_DP else RING_DP).dp.toPx()
    drawCircle(fill)
    drawCircle(
        if (listening) accent else edge,
        radius = size.minDimension / 2 - ring / 2,
        style = Stroke(ring),
    )
    if (state == OrbState.Thinking) {
        val inset = ring / 2
        drawArc(
            color = accent,
            startAngle = if (reduceMotion) -45f else sweep - 90f,
            sweepAngle = ARC_SWEEP,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - ring, size.height - ring),
            style = Stroke(ring * 1.5f, cap = StrokeCap.Round),
        )
    }
    val unit = size.minDimension / UNITS
    val line = Stroke(2.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (state == OrbState.Speaking) {
        drawBud(unit, accent, ink, line)
    } else {
        // At rest the petals are short, thin and only faintly tinted; rose appears only while listening.
        val petalFill = if (listening) accent else accent.copy(alpha = REST_PETAL_ALPHA)
        val length = if (listening) 1f else REST_PETAL_LENGTH
        drawPetals(unit, PetalLook(petalFill, ink, line), if (listening) PETAL_OPEN_DEGREES else 0f, length)
        drawMic(unit, ink, line)
    }
}

/** The fill, outline colour and outline stroke of the petals. */
private class PetalLook(
    val fill: Color,
    val ink: Color,
    val line: Stroke,
)

private fun DrawScope.drawPetals(
    unit: Float,
    look: PetalLook,
    open: Float,
    length: Float = 1f,
) {
    val petal =
        Path().apply {
            moveTo(50f * unit, 68f * unit)
            cubicTo(30f * unit, 68f * unit, 14f * unit, 56f * unit, 14f * unit, 38f * unit)
            cubicTo(30f * unit, 40f * unit, 44f * unit, 50f * unit, 50f * unit, 68f * unit)
            close()
        }
    val pivot = Offset(50f * unit, 68f * unit)
    scale(length, length, pivot) {
        rotate(-open, pivot) {
            drawPath(petal, look.fill)
            drawPath(petal, look.ink, style = look.line)
        }
        // The right petal is the left one mirrored.
        scale(-1f, 1f, Offset(50f * unit, 0f)) {
            rotate(-open, pivot) {
                drawPath(petal, look.fill)
                drawPath(petal, look.ink, style = look.line)
            }
        }
    }
}

private fun DrawScope.drawMic(
    unit: Float,
    ink: Color,
    line: Stroke,
) {
    val body =
        Path().apply {
            addRoundRect(RoundRect(42f * unit, 22f * unit, 58f * unit, 56f * unit, CornerRadius(8f * unit)))
        }
    drawPath(body, ink, style = line)
    drawLine(ink, Offset(45f * unit, 32f * unit), Offset(55f * unit, 32f * unit), line.width, StrokeCap.Round)
    drawLine(ink, Offset(45f * unit, 39f * unit), Offset(55f * unit, 39f * unit), line.width, StrokeCap.Round)
    drawLine(ink, Offset(45f * unit, 46f * unit), Offset(55f * unit, 46f * unit), line.width, StrokeCap.Round)
    drawArc(
        color = ink,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(35f * unit, 36f * unit),
        size = Size(30f * unit, 30f * unit),
        style = line,
    )
    drawLine(ink, Offset(50f * unit, 66f * unit), Offset(50f * unit, 78f * unit), line.width, StrokeCap.Round)
    drawLine(ink, Offset(42f * unit, 78f * unit), Offset(58f * unit, 78f * unit), line.width, StrokeCap.Round)
}

private fun DrawScope.drawBud(
    unit: Float,
    accent: Color,
    ink: Color,
    line: Stroke,
) {
    val centre =
        Path().apply {
            moveTo(50f * unit, 66f * unit)
            cubicTo(38f * unit, 54f * unit, 38f * unit, 36f * unit, 50f * unit, 22f * unit)
            cubicTo(62f * unit, 36f * unit, 62f * unit, 54f * unit, 50f * unit, 66f * unit)
            close()
        }
    drawPetals(unit, PetalLook(accent, ink, line), PETAL_OPEN_DEGREES)
    drawPath(centre, accent)
    drawPath(centre, ink, style = line)
    val stem =
        Path().apply {
            moveTo(50f * unit, 66f * unit)
            cubicTo(50f * unit, 74f * unit, 52f * unit, 80f * unit, 51f * unit, 86f * unit)
        }
    drawPath(stem, ink, style = line)
}
