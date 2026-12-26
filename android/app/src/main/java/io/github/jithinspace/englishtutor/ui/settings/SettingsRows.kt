package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle

/** Every row of the Settings list is at least this tall (above the 48 dp touch minimum). */
internal val SettingsRowHeight = 52.dp

/** The hairline between two rows. */
@Composable
internal fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

/**
 * A setting that changes one thing: its label, an optional "?" right after it (a separate button), and the switch
 * alone at the right edge. The label and the free space around the switch both toggle it.
 */
@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    help: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = SettingsRowHeight),
    ) {
        Text(
            label,
            style = RowTitleStyle,
            modifier =
                Modifier
                    .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                    .padding(vertical = 14.dp),
        )
        help()
        // The space up to the switch, and the switch itself, toggle too; TalkBack hears only the labelled part.
        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = SettingsRowHeight)
                    .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
                    .clearAndSetSemantics {},
        ) {
            Switch(checked = checked, onCheckedChange = null)
        }
    }
    RowDivider()
}

/** A setting with a few fixed values: the label, the value in use and a chevron. A tap opens the pop-up list. */
@Composable
internal fun ValueListRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = SettingsRowHeight),
    ) {
        Text(label, style = RowTitleStyle, modifier = Modifier.weight(1f))
        Text(value, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Chevron()
    }
    RowDivider()
}

/** A row that opens another place: its label and a chevron. [muted] is the quiet grey of Sign out. */
@Composable
internal fun LinkListRow(
    label: String,
    onClick: () -> Unit,
    chevron: Boolean = true,
    muted: Boolean = false,
    enabled: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = SettingsRowHeight),
    ) {
        Text(
            label,
            style = RowTitleStyle,
            color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            fontWeight = if (muted) FontWeight.Normal else null,
            modifier = Modifier.weight(1f),
        )
        if (chevron) Chevron()
    }
    RowDivider()
}

@Composable
private fun Chevron() {
    Icon(
        painterResource(R.drawable.ic_caret_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
    )
}

/** A list row with a picture or an initial on the left and two lines of words; [end] is the right side. */
@Composable
internal fun PersonRow(
    onClick: () -> Unit,
    start: @Composable () -> Unit,
    title: String,
    subtitle: String,
    end: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .defaultMinSize(minHeight = SettingsRowHeight)
                .padding(vertical = 6.dp),
    ) {
        start()
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = RowTitleStyle)
            Text(subtitle, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }
    RowDivider()
}
