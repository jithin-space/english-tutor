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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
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
private const val UNDERLAY_REST = 0.3f
private const val UNDERLAY_LISTENING = 0.6f
private const val UNDERLAY_SPEAKING = 0.4f
private const val PETAL_LINE = 1.8f
private const val MIC_LINE = 3f
private const val STEM_LINE = 2f
private const val BUD_SCALE = 0.94f
private const val ARC_MS = 2200
private const val ARC_SWEEP = 100f
private const val ARROW_HALF_DP = 14
private const val ARROW_LINE_DP = 3
private const val ARROW_HEAD = 0.7f
private const val ARROW_DIM = 0.35f
private const val BIN_ZONE_DP = 36f

/**
 * The Lilibo talk button: a 72 dp circle with a mic and two petals. Idle: the petals breathe. Listening: they open
 * with the mic [level]. Thinking: they close and a slow arc runs on the ring. Speaking: the mic crossfades to a bud
 * and the petals pulse (see [rememberPetalPose]).
 *
 * A press shorter than [TAP_MAX_MILLIS] is a tap: [onTapStart] runs after [onPress] and the recording stays on until
 * the next tap calls [onRelease]. A longer press is a hold: letting go calls [onRelease], unless the finger is on the
 * bin, [BIN_DISTANCE_DP] to the left of the button, which calls [onCancel] instead ([onOverBin] tells the page when
 * the finger is on it). While recording the button is a rose disc with a send arrow. TalkBack cannot hold a press, so
 * a double tap starts the recording (tap mode) and the next double tap sends it.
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
    level: State<Float>? = null,
    overBin: Boolean = false,
    onOverBin: (Boolean) -> Unit = {},
) {
    val gesture = TalkGesture(state, tapMode, enabled, talkMode, TalkActions(onPress, onTapStart, onRelease, onCancel))
    val current by rememberUpdatedState(gesture)
    val onOverBinNow by rememberUpdatedState(onOverBin)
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
    val pose = rememberPetalPose(state, level, reduceMotion)
    Canvas(
        modifier =
            modifier
                .size(ButtonSize)
                .talkSemantics(state, enabled, onPress, onTapStart, onRelease)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val bin =
                            BinZone(
                                Offset(size.width / 2f - BIN_DISTANCE_DP.dp.toPx(), size.height / 2f),
                                BIN_ZONE_DP.dp.toPx(),
                            )
                        // What the button does is read when the finger lands, not when the last gesture ended.
                        runTalkGesture({ current }, bin, { onOverBinNow(it) }) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                },
    ) {
        drawTalkFace(state, colors, sweep, reduceMotion)
        if (state == OrbState.Listening) {
            drawSendArrow(colors.fill.copy(alpha = if (overBin) ARROW_DIM else 1f))
        } else {
            drawPetalLayers(state, colors, pose)
        }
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
    currentTalk: () -> TalkGesture,
    bin: BinZone,
    onOverBin: (Boolean) -> Unit,
    tick: () -> Unit,
) {
    val down = awaitFirstDown(requireUnconsumed = false)
    // Read now: the screen may have changed (recording started, her reply arrived) since the last gesture ended.
    val talk = currentTalk()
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
    var wasOver = false
    val up =
        try {
            trackPointer(down.id) { position ->
                val over = bin.contains(position)
                if (over != wasOver) {
                    wasOver = over
                    onOverBin(over)
                    if (over) tick()
                }
            }
        } catch (cancelled: CancellationException) {
            // The gesture was cut off (the screen went away): never leave the microphone on, never send.
            onOverBin(false)
            talk.actions.onCancel()
            throw cancelled
        }
    onOverBin(false)
    when {
        bin.contains(up.position) -> talk.actions.onCancel()
        talk.talkMode == TalkMode.Tap -> talk.actions.onTapStart()
        talk.talkMode == TalkMode.Hold -> talk.actions.onRelease()
        up.uptimeMillis - down.uptimeMillis < TAP_MAX_MILLIS -> talk.actions.onTapStart()
        else -> talk.actions.onRelease()
    }
}

/** Follows the pointer [id] until it is lifted; returns its last change. */
private suspend fun AwaitPointerEventScope.trackPointer(
    id: PointerId,
    onMove: (Offset) -> Unit = {},
): PointerInputChange {
    var last: PointerInputChange
    do {
        val event = awaitPointerEvent(PointerEventPass.Main)
        last = event.changes.firstOrNull { it.id == id } ?: event.changes.first()
        last.consume()
        onMove(last.position)
    } while (last.pressed)
    return last
}

/** Where the bin is, in the button's own coordinates: a finger within [radius] of [centre] is on it. */
private class BinZone(
    val centre: Offset,
    val radius: Float,
) {
    fun contains(position: Offset): Boolean = (position - centre).getDistance() <= radius
}

/** A white-on-rose arrow pointing up: "send". */
private fun DrawScope.drawSendArrow(color: Color) {
    val centre = Offset(size.width / 2f, size.height / 2f)
    val half = ARROW_HALF_DP.dp.toPx()
    val line = Stroke(ARROW_LINE_DP.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val path =
        Path().apply {
            moveTo(centre.x, centre.y + half)
            lineTo(centre.x, centre.y - half)
            moveTo(centre.x - half * ARROW_HEAD, centre.y - half * (1f - ARROW_HEAD))
            lineTo(centre.x, centre.y - half)
            lineTo(centre.x + half * ARROW_HEAD, centre.y - half * (1f - ARROW_HEAD))
        }
    drawPath(path, color, style = line)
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
    drawCircle(if (listening) accent else fill)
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
}

/**
 * The drawn parts, in Arjun's 110 x 128 viewport scaled to the button: the side petals (turned by the pose), then
 * the mic, or while Lily speaks the third petal and the stem, crossfaded by [PetalPose.bud]. Outline: the edge colour
 * at rest, rose while listening or speaking; the soft fill under each petal is rose at 30, 60 or 40 percent.
 */
private fun DrawScope.drawPetalLayers(
    state: OrbState,
    colors: TalkColors,
    pose: PetalPose,
) {
    val unit = size.minDimension / PETAL_VIEW_HEIGHT
    val left = (size.width - PETAL_VIEW_WIDTH * unit) / 2
    val active = state == OrbState.Listening || state == OrbState.Speaking
    val outline = if (active) colors.accent else colors.edge
    val underlay =
        colors.accent.copy(
            alpha =
                when (state) {
                    OrbState.Listening -> UNDERLAY_LISTENING
                    OrbState.Speaking -> UNDERLAY_SPEAKING
                    else -> UNDERLAY_REST
                },
        )
    val bud = pose.bud.value
    val pivot = Offset(PIVOT_X, PIVOT_Y)
    withTransform({
        translate(left, 0f)
        scale(unit, unit, Offset.Zero)
    }) {
        val line = Stroke(PETAL_LINE, cap = StrokeCap.Round, join = StrokeJoin.Round)
        rotate(-pose.angle.value, pivot) { drawPetal(PetalArt.left, underlay, outline, line) }
        rotate(pose.angle.value, pivot) { drawPetal(PetalArt.right, underlay, outline, line) }
        if (bud > 0f) {
            scale(BUD_SCALE, pivot) { drawPetal(PetalArt.centre, underlay, outline, line, alpha = bud) }
            drawPath(PetalArt.stem, colors.ink.copy(alpha = bud), style = Stroke(STEM_LINE, cap = StrokeCap.Round))
        }
        if (bud < 1f) drawMic(colors, 1f - bud)
    }
}

private fun DrawScope.drawPetal(
    petal: PetalPaths,
    underlay: Color,
    outline: Color,
    line: Stroke,
    alpha: Float = 1f,
) {
    drawPath(petal.underlay, underlay.copy(alpha = underlay.alpha * alpha))
    drawPath(petal.outline, outline.copy(alpha = outline.alpha * alpha), style = line)
}

private fun DrawScope.drawMic(
    colors: TalkColors,
    alpha: Float,
) {
    val line = Stroke(MIC_LINE, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(PetalArt.capsule, colors.fill.copy(alpha = alpha))
    drawPath(PetalArt.capsule, colors.ink.copy(alpha = alpha), style = line)
    drawPath(PetalArt.cup, colors.ink.copy(alpha = alpha), style = line)
}
