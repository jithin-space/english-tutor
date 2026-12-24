package io.github.jithinspace.englishtutor.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R

/**
 * A row that opens a window with the choices: the label, the value on the right (or "Choose" in rose when nothing is
 * set, never a value that only looks real), and a chevron. [error] is the red border after Continue was tapped.
 */
@Composable
fun ValueRow(
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    error: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Surface(
        shape = RoundedCornerShape(Chooser.TileRadius),
        color = if (pressed) Chooser.tint(Chooser.PRESSED_ALPHA) else scheme.background,
        border = BorderStroke(Chooser.BORDER_DP.dp, if (error) Chooser.error() else scheme.outline),
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else Chooser.DISABLED_ALPHA)
                .selectable(
                    selected = false,
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = source,
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.defaultMinSize(minHeight = Chooser.ValueRowHeight).padding(14.dp),
        ) {
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Text(
                label,
                style = Chooser.label(chosen = false),
                color = scheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (value == null) {
                Text(
                    stringResource(R.string.chooser_choose),
                    style = Chooser.label(chosen = true).copy(fontWeight = FontWeight.Bold),
                    color = scheme.primary,
                )
            } else {
                Text(value, style = Chooser.label(chosen = false), color = scheme.onSurfaceVariant)
            }
            Icon(
                painterResource(R.drawable.ic_caret_right),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
