package io.github.jithinspace.englishtutor.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private const val DIMMED = 0.5f
private val TextTileMinHeight = 56.dp

/**
 * A picture tile: pick one (round badge) or pick several ([multiple], square badge). Picture at the top left, badge
 * at the top right, label under them, an optional second line. Always a 2 dp border, so a tap moves nothing.
 * [icon] or [leading] is the 26 dp picture; with neither, the tile is the label and the badge only. [extra] is a
 * field that opens inside the same tile ("Other").
 */
@Composable
fun ChoiceTile(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    @DrawableRes icon: Int? = null,
    leading: (@Composable () -> Unit)? = null,
    multiple: Boolean = false,
    enabled: Boolean = true,
    error: Boolean = false,
    dimmed: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val container = Chooser.fill(pressed, selected)
    val press =
        if (multiple) {
            Modifier.toggleable(
                value = selected,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = source,
                indication = null,
                onValueChange = { onClick() },
            )
        } else {
            Modifier.selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                interactionSource = source,
                indication = null,
                onClick = onClick,
            )
        }
    Surface(
        shape = RoundedCornerShape(Chooser.TileRadius),
        color = container,
        border = BorderStroke(Chooser.BORDER_DP.dp, Chooser.border(selected, error)),
        modifier =
            modifier
                .alpha(
                    if (!enabled) {
                        Chooser.DISABLED_ALPHA
                    } else if (dimmed && !selected) {
                        DIMMED
                    } else {
                        1f
                    },
                ),
    ) {
        Column {
            // Only the header is the tile's one control. A field in [extra] sits outside it, so TalkBack can reach it
            // and a tap in the field never ticks or unticks the tile.
            TileHeader(press, selected, multiple, error, label, text, icon, leading)
            if (extra != null) {
                Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) { extra() }
            }
        }
    }
}

@Composable
private fun TileHeader(
    press: Modifier,
    selected: Boolean,
    multiple: Boolean,
    error: Boolean,
    label: String,
    text: String?,
    @DrawableRes icon: Int?,
    leading: (@Composable () -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val textOnly = leading == null && icon == null
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        modifier =
            Modifier
                .fillMaxWidth()
                .then(
                    press,
                ).defaultMinSize(minHeight = if (textOnly) TextTileMinHeight else Chooser.TileMinHeight)
                .then(
                    if (textOnly) Modifier.padding(horizontal = 12.dp, vertical = 4.dp) else Modifier.chooserPadding(),
                ),
    ) {
        if (leading == null && icon == null) {
            // Text only: a compact row, the label and the circle or tick on one centred line.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    label,
                    style = Chooser.label(selected),
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(Chooser.TileGap))
                ChooserBadge(chosen = selected, multiple = multiple, error = error)
            }
        } else {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                if (leading != null) {
                    leading()
                } else if (icon != null) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = scheme.onBackground,
                        modifier = Modifier.size(Chooser.TileIcon),
                    )
                }
                Spacer(Modifier.weight(1f))
                ChooserBadge(chosen = selected, multiple = multiple, error = error)
            }
            Text(label, style = Chooser.label(selected), color = scheme.onBackground)
        }
        if (text != null) {
            Text(
                text,
                style = Chooser.label(chosen = false),
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** Signal bars for the level steps: [lit] of three bars in ink, the rest light. */
@Composable
fun LevelBars(lit: Int) {
    val on = MaterialTheme.colorScheme.onBackground
    val off = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(Chooser.TileIcon)) {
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
