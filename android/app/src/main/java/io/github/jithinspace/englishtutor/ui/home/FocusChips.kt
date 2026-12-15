package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.FocusArea
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.SheetShape
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val ChipShape = RoundedCornerShape(percent = 50)
private const val TIP_LINES = 3

/**
 * Up to three focus areas as short chips (#67). A chip has a caret so it reads as tappable without colour; tapping
 * it opens the tip in a bottom sheet. With none, one friendly line.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FocusAreas(
    areas: List<FocusArea>,
    openArea: Int?,
    onOpen: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_focus_areas).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(Spacing.m))
        if (areas.isEmpty()) {
            Text(
                text = stringResource(R.string.home_focus_empty),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                areas.forEachIndexed { index, area ->
                    FocusChip(area, selected = openArea == index, onClick = { onOpen(index) })
                }
            }
        }
    }
    areas.getOrNull(openArea ?: -1)?.let { FocusSheet(it, onDismiss = onClose) }
}

@Composable
private fun FocusChip(
    area: FocusArea,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val border =
        if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .background(MaterialTheme.colorScheme.surface, ChipShape)
                .border(border, ChipShape)
                .clickable(onClickLabel = stringResource(R.string.home_focus_open_tip), role = Role.Button) {
                    onClick()
                }.padding(horizontal = Spacing.l, vertical = Spacing.s),
    ) {
        Text(
            text = area.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            painter = painterResource(R.drawable.ic_caret_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The tip behind a chip: the full wording, what the learner said, and the better way. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusSheet(
    area: FocusArea,
    onDismiss: () -> Unit,
) {
    var expanded by remember(area) { mutableStateOf(false) }
    var overflows by remember(area) { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SheetShape) {
        // The content scrolls, so "Close" is reachable at 200% text with a long tip.
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.page)
                    .navigationBarsPadding()
                    .padding(bottom = Spacing.m),
        ) {
            Text(
                text = area.title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (area.detail.isNotBlank()) {
                Text(
                    text = area.detail,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (expanded) Int.MAX_VALUE else TIP_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                )
                if (overflows && !expanded) {
                    TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.home_focus_show_more))
                    }
                }
            }
            if (area.example.isNotBlank()) {
                Text(
                    stringResource(R.string.home_focus_example, area.example),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (area.fix.isNotBlank()) {
                Text(
                    stringResource(R.string.home_focus_fix, area.fix),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.home_focus_close))
            }
        }
    }
}
