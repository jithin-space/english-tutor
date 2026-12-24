package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion
import kotlinx.coroutines.delay

private const val BAR_COUNT = 40
private const val TICK_MS = 60L
private val StripHeight = 48.dp
private val BarWidth = 3.dp
private val BarGap = 4.dp
private val MinBar = 4.dp
private val MaxExtra = 44.dp
private val FlatBar = 2.dp
private val LevelBarHeight = 8.dp

/** Height in dp of a bar for a mic [level] of 0 to 1: 4 dp for silence up to 48 dp for full level. */
internal fun barHeightDp(level: Float): Float = MinBar.value + level.coerceIn(0f, 1f) * MaxExtra.value

/**
 * What the microphone hears, so the learner can see that it works. Idle: a flat line. Listening: 40 bars that scroll
 * left, a new one every 60 ms. With reduce motion: one bar that fills with the level. The strip is for the eyes only;
 * the status line says "Listening" for TalkBack.
 */
@Composable
internal fun WaveStrip(
    listening: Boolean,
    level: State<Float>,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = rememberReduceMotion()
    val bars = remember { mutableStateListOf<Float>().apply { repeat(BAR_COUNT) { add(0f) } } }
    LaunchedEffect(listening, reduceMotion) {
        repeat(BAR_COUNT) { bars[it] = 0f }
        while (listening && !reduceMotion) {
            delay(TICK_MS)
            bars.removeAt(0)
            bars.add(level.value)
        }
    }
    val accent = MaterialTheme.colorScheme.onBackground
    val muted = TutorTheme.colors.barMuted
    val track = TutorTheme.colors.track
    Canvas(modifier = modifier.fillMaxWidth().height(StripHeight).clearAndSetSemantics {}) {
        when {
            reduceMotion -> if (listening) drawLevelBar(level.value, track, accent)
            else -> drawWave(bars, listening, muted, accent)
        }
    }
}

private fun DrawScope.drawWave(
    bars: List<Float>,
    listening: Boolean,
    muted: Color,
    accent: Color,
) {
    if (!listening) return
    val width = BarWidth.toPx()
    val pitch = width + BarGap.toPx()
    // A narrow screen shows fewer, newest bars, so the strip never runs off the edge.
    val fit = ((size.width + BarGap.toPx()) / pitch).toInt().coerceIn(1, BAR_COUNT)
    val shown = bars.takeLast(fit)
    val left = (size.width - (fit * pitch - BarGap.toPx())) / 2
    shown.forEachIndexed { index, value ->
        // Silence is a flat muted line, so the learner sees that the microphone hears nothing.
        val silent = !listening || value <= 0.02f
        val height = if (silent) FlatBar.toPx() else barHeightDp(value).dp.toPx()
        drawRoundRect(
            color = if (silent) muted else accent,
            topLeft = Offset(left + index * pitch, (size.height - height) / 2),
            size = Size(width, height),
            cornerRadius = CornerRadius(width / 2),
        )
    }
}

private fun DrawScope.drawLevelBar(
    level: Float,
    track: Color,
    accent: Color,
) {
    val height = LevelBarHeight.toPx()
    val top = (size.height - height) / 2
    val corner = CornerRadius(height / 2)
    drawRoundRect(track, Offset(0f, top), Size(size.width, height), corner)
    drawRoundRect(accent, Offset(0f, top), Size(size.width * level.coerceIn(0f, 1f), height), corner)
}
