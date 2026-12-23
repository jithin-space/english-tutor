package io.github.jithinspace.englishtutor.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.ui.theme.PillShape

private val BarHeight = 76.dp
private val IconPillWidth = 56.dp
private val IconPillHeight = 30.dp

/**
 * Bottom tabs, Home and Progress (Settings is behind the avatar at the top right). The selected tab is a soft pill
 * behind the icon plus a bold word, so it never relies on colour alone. It keeps clear of the system navigation
 * bar (gesture or three buttons) with navigationBarsPadding.
 */
@Composable
fun TabBar(
    selected: Tab?,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Tab.entries.forEach { tab ->
                TabItem(tab, active = tab == selected, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TabItem(
    tab: Tab,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier
                .heightIn(min = BarHeight)
                .selectable(selected = active, role = Role.Tab, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .width(IconPillWidth)
                    .heightIn(min = IconPillHeight)
                    .background(
                        if (active) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background,
                        PillShape,
                    ),
        ) {
            // The label names the tab, so the icon itself is decorative.
            Icon(painterResource(tab.icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(tab.label),
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Normal,
            color = color,
        )
    }
}
