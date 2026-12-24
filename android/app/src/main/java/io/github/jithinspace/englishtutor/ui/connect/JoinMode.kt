package io.github.jithinspace.englishtutor.ui.connect

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

/** The two ways to join. Only one is on the screen at a time. */
enum class JoinMode(
    @StringRes val label: Int,
) {
    Scan(R.string.join_mode_scan),
    Type(R.string.join_mode_type),
}

/**
 * Scan | Type: two equal segments, the chosen one with a tick, a thicker border and bold text. It is a group of
 * tabs for TalkBack ("Scan, selected, tab 1 of 2").
 */
@Composable
internal fun JoinModeSwitch(
    selected: JoinMode,
    onSelect: (JoinMode) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier =
            Modifier
                .fillMaxWidth()
                .selectableGroup()
                .semantics { collectionInfo = CollectionInfo(rowCount = 1, columnCount = JoinMode.entries.size) },
    ) {
        JoinMode.entries.forEach { mode ->
            val chosen = mode == selected
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.background,
                border =
                    BorderStroke(
                        if (chosen) 3.dp else 1.5.dp,
                        if (chosen) TutorTheme.colors.chosenEdge else MaterialTheme.colorScheme.outline,
                    ),
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .selectable(selected = chosen, role = Role.Tab, onClick = { onSelect(mode) }),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = Spacing.s),
                ) {
                    if (chosen) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.padding(end = 6.dp).size(18.dp),
                        )
                    }
                    Text(
                        stringResource(mode.label),
                        style = RowTitleStyle,
                        fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Normal,
                        color =
                            if (chosen) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}
