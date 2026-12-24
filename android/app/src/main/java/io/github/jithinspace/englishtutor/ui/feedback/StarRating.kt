package io.github.jithinspace.englishtutor.ui.feedback

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import kotlin.math.cos
import kotlin.math.sin

private const val STARS = 5
private const val STAR_POINTS = 5
private val StarSize = 40.dp
private val StarLine = 2.dp

/** The word under the stars for each value, so a star is never the only sign. */
private val StarWords =
    listOf(
        R.string.feedback_star_1,
        R.string.feedback_star_2,
        R.string.feedback_star_3,
        R.string.feedback_star_4,
        R.string.feedback_star_5,
    )

/** Five stars in a radio group: the chosen one and the ones before it are filled with ink; the word says the value. */
@Composable
internal fun StarRow(
    rating: Int?,
    enabled: Boolean,
    onRate: (Int) -> Unit,
) {
    val group = stringResource(R.string.feedback_stars_title)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.selectableGroup().semantics { contentDescription = group },
        ) {
            for (value in 1..STARS) {
                val description =
                    stringResource(
                        R.string.feedback_stars_value,
                        value,
                        stringResource(
                            StarWords[
                                value -
                                    1,
                            ],
                        ),
                    )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier =
                        Modifier
                            .selectable(
                                selected = rating == value,
                                enabled = enabled,
                                role = Role.RadioButton,
                                onClick = { onRate(value) },
                            ).size(width = 56.dp, height = 56.dp)
                            .semantics { contentDescription = description },
                ) {
                    StarShape(filled = rating != null && value <= rating, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Text(
            text = stringResource(if (rating == null) R.string.feedback_stars_hint else StarWords[rating - 1]),
            style = RowTitleStyle,
            fontWeight = FontWeight.Bold.takeIf { rating != null },
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun StarShape(
    filled: Boolean,
    color: Color,
) {
    Canvas(Modifier.size(StarSize)) {
        val path = starPath(size.minDimension / 2f, Offset(size.width / 2f, size.height / 2f))
        if (filled) {
            drawPath(path, color, style = Fill)
        }
        drawPath(path, color, style = Stroke(width = StarLine.toPx(), join = StrokeJoin.Round))
    }
}

private const val INNER_RATIO = 0.45f

private fun DrawScope.starPath(
    radius: Float,
    centre: Offset,
): Path {
    val path = Path()
    val step = Math.PI / STAR_POINTS
    for (i in 0 until STAR_POINTS * 2) {
        val r = if (i % 2 == 0) radius * 0.9f else radius * 0.9f * INNER_RATIO
        val angle = -Math.PI / 2 + i * step
        val x = centre.x + (r * cos(angle)).toFloat()
        val y = centre.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
