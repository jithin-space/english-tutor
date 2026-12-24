package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

/** Yes or no, to agree or include (consent): a 28 dp box with a tick; bold label when on; red box when [error]. */
@Composable
fun TickBox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Surface(
        shape = RoundedCornerShape(Chooser.TileRadius),
        color = Chooser.fill(pressed, chosen = false),
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else Chooser.DISABLED_ALPHA)
                .toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Checkbox,
                    interactionSource = source,
                    indication = null,
                    onValueChange = onCheckedChange,
                ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .defaultMinSize(
                        minHeight = Chooser.RowMinHeight,
                    ).padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            val shape = RoundedCornerShape(8.dp)
            if (checked) {
                Surface(shape = shape, color = TutorTheme.colors.chosenEdge, modifier = Modifier.size(28.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = scheme.background,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .size(
                            28.dp,
                        ).border(Chooser.BORDER_DP.dp, if (error) Chooser.error() else scheme.outline, shape),
                )
            }
            Text(label, style = Chooser.label(checked), color = scheme.onBackground)
        }
    }
}

/** Yes or no that takes effect now (Faster replies, Lily speaks): a 52 x 32 switch and a label, bold when on. */
@Composable
fun ToggleRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Chooser.RowMinHeight)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(vertical = 8.dp)
                .alpha(if (enabled) 1f else Chooser.DISABLED_ALPHA),
    ) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = TutorTheme.colors.chosenEdge,
                    checkedThumbColor = scheme.background,
                    uncheckedTrackColor = scheme.surfaceVariant,
                    uncheckedThumbColor = scheme.outline,
                    uncheckedBorderColor = scheme.outline,
                ),
        )
        Text(label, style = Chooser.label(checked), color = scheme.onBackground)
    }
}
