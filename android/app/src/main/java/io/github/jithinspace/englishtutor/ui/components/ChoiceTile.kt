package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle

private val TileShape = RoundedCornerShape(14.dp)
private const val TINT = 0.15f
private const val DIMMED = 0.5f

/**
 * One answer in a welcome question (join-flow spec 4c). Always a 2 dp border (grey, or rose when chosen), so a tap
 * moves nothing. Chosen is shown by the filled tick circle, the border and bold text, never by colour alone.
 * [leading] is the 20 dp picture inside the 36 dp circle; without it the circle is an empty ring until chosen.
 */
@Composable
fun ChoiceTile(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    dimmed: Boolean = false,
    role: Role = Role.RadioButton,
    leading: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (selected) tileTint(scheme.primary, scheme.background) else scheme.background
    Surface(
        shape = TileShape,
        color = container,
        border = BorderStroke(2.dp, if (selected) scheme.primary else scheme.outlineVariant),
        modifier =
            modifier
                .alpha(if (dimmed && !selected) DIMMED else 1f)
                .selectable(selected = selected, role = role, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            TileMark(selected, leading)
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    label,
                    style = RowTitleStyle,
                    fontWeight = if (selected) FontWeight.Bold else null,
                    color = scheme.onBackground,
                )
                if (text != null) Text(text, style = SecondaryStyle, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** The 36 dp circle: a ring with the picture, or the rose circle with a tick once chosen. */
@Composable
private fun TileMark(
    selected: Boolean,
    leading: (@Composable () -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val base = Modifier.size(36.dp)
    if (selected) {
        Box(contentAlignment = Alignment.Center, modifier = base.border(2.dp, scheme.primary, CircleShape)) {
            Surface(shape = CircleShape, color = scheme.primary, modifier = Modifier.size(36.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    } else {
        Box(contentAlignment = Alignment.Center, modifier = base.border(1.5.dp, scheme.outline, CircleShape)) {
            leading?.invoke()
        }
    }
}

/** Signal bars for the level steps: [lit] of three bars in ink, the rest light. */
@Composable
fun LevelBars(lit: Int) {
    val on = MaterialTheme.colorScheme.onBackground
    val off = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(20.dp)) {
        val bar = size.width / 5f
        repeat(3) { i ->
            val height = size.height * (0.4f + 0.3f * i)
            drawRoundRect(
                color = if (i < lit) on else off,
                topLeft = Offset(bar * (i * 1.5f + 0.25f), size.height - height),
                size = Size(bar, height),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

/** Kept for previews and tests of the colours a tile uses. */
internal fun tileTint(
    primary: Color,
    background: Color,
): Color = primary.copy(alpha = TINT).compositeOver(background)
