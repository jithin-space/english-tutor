package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp

private const val UNITS = 100f
private const val IN_DEGREES = 12f
private const val OUT_DEGREES = 16f
private const val STROKE_UNITS = 2f

/**
 * Lily's mark, drawn in code. Closed: the centre petal and the stem, outline only. Open: two petals on each side
 * (one turned in, one turned out), the centre petal and the stem, filled with the accent. Decorative: TalkBack
 * skips it.
 */
@Composable
fun LilyMark(
    size: Dp,
    open: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.size(size).clearAndSetSemantics {}) {
        val unit = this.size.minDimension / UNITS
        val line = Stroke(width = STROKE_UNITS * unit, cap = StrokeCap.Round)
        drawLily(unit, open, accent, ink, line)
    }
}

private fun DrawScope.drawLily(
    unit: Float,
    open: Boolean,
    accent: Color,
    ink: Color,
    line: Stroke,
) {
    val fill = if (open) accent else Color.Transparent
    if (open) {
        val pivot = Offset(50f * unit, 68f * unit)
        val petal = sidePetal(unit)
        listOf(OUT_DEGREES * -1f, IN_DEGREES).forEach { angle ->
            drawPetalPair(petal, pivot, angle, unit, Triple(fill, ink, line))
        }
    }
    val centre =
        Path().apply {
            moveTo(50f * unit, 66f * unit)
            cubicTo(38f * unit, 54f * unit, 38f * unit, 36f * unit, 50f * unit, 22f * unit)
            cubicTo(62f * unit, 36f * unit, 62f * unit, 54f * unit, 50f * unit, 66f * unit)
            close()
        }
    drawPath(centre, fill)
    drawPath(centre, ink, style = line)
    val stem =
        Path().apply {
            moveTo(50f * unit, 66f * unit)
            cubicTo(50f * unit, 74f * unit, 52f * unit, 80f * unit, 51f * unit, 86f * unit)
        }
    drawPath(stem, ink, style = line)
}

private fun sidePetal(unit: Float) =
    Path().apply {
        moveTo(50f * unit, 68f * unit)
        cubicTo(30f * unit, 68f * unit, 14f * unit, 56f * unit, 14f * unit, 38f * unit)
        cubicTo(30f * unit, 40f * unit, 44f * unit, 50f * unit, 50f * unit, 68f * unit)
        close()
    }

/** The left petal turned by [degrees], and the right one as its mirror image. */
private fun DrawScope.drawPetalPair(
    petal: Path,
    pivot: Offset,
    degrees: Float,
    unit: Float,
    look: Triple<Color, Color, Stroke>,
) {
    val (fill, ink, line) = look
    rotate(degrees, pivot) {
        drawPath(petal, fill)
        drawPath(petal, ink, style = line)
    }
    scale(-1f, 1f, Offset(50f * unit, 0f)) {
        rotate(degrees, pivot) {
            drawPath(petal, fill)
            drawPath(petal, ink, style = line)
        }
    }
}
