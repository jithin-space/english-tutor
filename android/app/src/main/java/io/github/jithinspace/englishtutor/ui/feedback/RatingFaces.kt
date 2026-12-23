package io.github.jithinspace.englishtutor.ui.feedback

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle

private val FaceSize = 48.dp
private val LineWidth = 1.75.dp

/** The three faces and the value each one sends: the server still takes 1 to 5, so Hard is 1, Okay 3, Great 5. */
internal enum class Face(
    val rating: Int,
    val label: Int,
) {
    Hard(1, R.string.feedback_hard),
    Okay(3, R.string.feedback_okay),
    Great(5, R.string.feedback_great),
}

/** Three drawn faces in a radio group. The chosen one is filled with ink, so it is not shown by colour alone. */
@Composable
internal fun FaceRow(
    rating: Int?,
    enabled: Boolean,
    onRate: (Int) -> Unit,
) {
    val group = stringResource(R.string.feedback_title)
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = group },
    ) {
        Face.entries.forEach { face ->
            FaceChoice(face, selected = rating == face.rating, enabled = enabled, onClick = { onRate(face.rating) })
        }
    }
}

@Composable
private fun FaceChoice(
    face: Face,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.background
    val label = stringResource(face.label)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Canvas(
            Modifier
                .size(FaceSize)
                .background(if (selected) ink else Color.Transparent, CircleShape)
                .border(BorderStroke(LineWidth, ink), CircleShape)
                .clearAndSetSemantics {},
        ) {
            drawFace(face, if (selected) paper else ink)
        }
        Text(
            label,
            style = SecondaryStyle,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

private fun DrawScope.drawFace(
    face: Face,
    color: Color,
) {
    val stroke = Stroke(width = LineWidth.toPx(), cap = StrokeCap.Round)
    val eyeY = size.height * EYE_Y
    val eyeDx = size.width * EYE_DX
    val dot = Size(stroke.width * 1.4f, stroke.width * 1.4f)
    listOf(-eyeDx, eyeDx).forEach { dx ->
        drawOval(color, Offset(size.width / 2 + dx - dot.width / 2, eyeY - dot.height / 2), dot)
    }
    val mouthY = size.height * MOUTH_Y
    val half = size.width * MOUTH_HALF
    val bend =
        when (face) {
            Face.Hard -> -size.height * MOUTH_BEND
            Face.Okay -> 0f
            Face.Great -> size.height * MOUTH_BEND
        }
    val mouth =
        Path().apply {
            moveTo(size.width / 2 - half, mouthY)
            quadraticTo(size.width / 2, mouthY + bend * 2, size.width / 2 + half, mouthY)
        }
    drawPath(mouth, color, style = stroke)
}

private const val EYE_Y = 0.38f
private const val EYE_DX = 0.17f
private const val MOUTH_Y = 0.62f
private const val MOUTH_HALF = 0.2f
private const val MOUTH_BEND = 0.1f
