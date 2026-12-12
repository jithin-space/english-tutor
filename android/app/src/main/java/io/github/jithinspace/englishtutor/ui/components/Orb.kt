package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion

private val RestSize = 138.dp
private val ListeningSize = 150.dp
private val RestRing = 30.dp
private val ListeningRing = 9.dp
private const val BREATHE_MS = 4000
private const val RIPPLE_MS = 1600
private const val ARC_MS = 2200
private const val ARC_SWEEP = 100f
private const val LEVEL_GROWTH = 0.08f
private const val RING_STROKE_DP = 1.5f

private class OrbPalette(
    val stops: Array<Pair<Float, Color>>,
)

private val LightOrb =
    OrbPalette(
        arrayOf(
            0f to Color(0xFFF7D6C3),
            0.3f to Color(0xFFDE8A5F),
            0.72f to Color(0xFFAE5129),
            1f to Color(0xFF6B2F14),
        ),
    )
private val DarkOrb =
    OrbPalette(
        arrayOf(
            0f to Color(0xFFFAD9C6),
            0.3f to Color(0xFFF0A27A),
            0.72f to Color(0xFFC0653B),
            1f to Color(0xFF7A3518),
        ),
    )

/**
 * The signature element: a terracotta orb with a glow and one thin ring. It breathes when idle, grows with the
 * microphone [level] while listening, shows a slow arc while thinking and ripples while speaking.
 * With reduce motion it stays still; the state is then only in the text beside it.
 */
@Composable
fun Orb(
    state: OrbState,
    level: State<Float>,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val palette = if (isSystemInDarkTheme()) DarkOrb else LightOrb
    val accent = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "orb")
    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(BREATHE_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val arc by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(ARC_MS, easing = LinearEasing)),
        label = "arc",
    )
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(RIPPLE_MS, easing = LinearEasing)),
        label = "ripple",
    )
    val smoothLevel by animateFloatAsState(
        targetValue = if (state == OrbState.Listening && !reduceMotion) level.value else 0f,
        animationSpec = tween(90),
        label = "level",
    )
    val body: Dp = if (state == OrbState.Listening) ListeningSize else RestSize
    val ringGap: Dp = if (state == OrbState.Listening) ListeningRing else RestRing
    val scale =
        when {
            reduceMotion -> 1f
            state == OrbState.Idle -> breathe
            state == OrbState.Listening -> 1f + smoothLevel * LEVEL_GROWTH
            else -> 1f
        }
    // The canvas is big enough for the glow and the ripples; the orb itself is centred in it.
    Box(modifier = modifier.size(body + RestRing * 2 + 24.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(body + RestRing * 2 + 24.dp)) {
            val radius = body.toPx() / 2 * scale
            val center = Offset(size.width / 2, size.height / 2)
            drawGlow(center, radius, accent)
            drawRing(center, radius + ringGap.toPx(), accent)
            if (!reduceMotion && state == OrbState.Speaking) drawRipples(center, radius, accent, ripple)
            drawBody(center, radius, palette)
            if (!reduceMotion && state == OrbState.Thinking) {
                drawThinkingArc(center, radius + ringGap.toPx(), accent, arc)
            }
        }
    }
}

private fun DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    accent: Color,
) {
    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.19f), Color.Transparent),
                center = center,
                radius = radius * 1.9f,
            ),
        radius = radius * 1.9f,
        center = center,
    )
}

private fun DrawScope.drawRing(
    center: Offset,
    radius: Float,
    accent: Color,
) {
    drawCircle(accent.copy(alpha = 0.45f), radius, center, style = Stroke(RING_STROKE_DP.dp.toPx()))
}

private fun DrawScope.drawBody(
    center: Offset,
    radius: Float,
    palette: OrbPalette,
) {
    // The highlight sits at 35% / 30% of the orb, so the light seems to come from the upper left.
    val highlight = Offset(center.x - radius + radius * 2 * 0.35f, center.y - radius + radius * 2 * 0.30f)
    drawCircle(
        brush = Brush.radialGradient(colorStops = palette.stops, center = highlight, radius = radius * 1.5f),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawRipples(
    center: Offset,
    radius: Float,
    accent: Color,
    phase: Float,
) {
    listOf(phase, (phase + 0.5f) % 1f).forEach { p ->
        drawCircle(
            color = accent.copy(alpha = 0.35f * (1f - p)),
            radius = radius + p * 36.dp.toPx(),
            center = center,
            style = Stroke(RING_STROKE_DP.dp.toPx()),
        )
    }
}

private fun DrawScope.drawThinkingArc(
    center: Offset,
    radius: Float,
    accent: Color,
    angle: Float,
) {
    drawArc(
        color = accent,
        startAngle = angle,
        sweepAngle = ARC_SWEEP,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
    )
}
