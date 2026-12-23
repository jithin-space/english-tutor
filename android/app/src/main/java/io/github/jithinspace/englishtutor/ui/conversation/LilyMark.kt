package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val SIDE_PETAL_DEGREES = 30f

/**
 * The small lily that marks Lily's lines: three petals in the accent colour. It is only a mark; the turn is spoken
 * to TalkBack as "Lily said ...", so this draws no semantics.
 */
@Composable
internal fun LilyMark(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
) {
    val colour = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.size(size).clearAndSetSemantics {}) {
        val w = this.size.width
        val h = this.size.height
        val base = Offset(w / 2, h)
        val petal =
            Path().apply {
                moveTo(base.x, base.y)
                cubicTo(base.x - w * 0.55f, h * 0.65f, base.x - w * 0.3f, 0f, base.x, 0f)
                cubicTo(base.x + w * 0.3f, 0f, base.x + w * 0.55f, h * 0.65f, base.x, base.y)
                close()
            }
        rotate(-SIDE_PETAL_DEGREES, base) { drawPath(petal, colour.copy(alpha = 0.7f)) }
        rotate(SIDE_PETAL_DEGREES, base) { drawPath(petal, colour.copy(alpha = 0.7f)) }
        drawPath(petal, colour)
    }
}
