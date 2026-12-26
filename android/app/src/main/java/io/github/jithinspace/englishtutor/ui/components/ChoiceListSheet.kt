package io.github.jithinspace.englishtutor.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** The least height of one row in a list of choices: a 48 dp touch target. */
private val ListRowHeight = 48.dp

/**
 * One compact row of a list of choices (48 dp or taller): an icon, the words, and the badge on the right, round for
 * one choice and square for several. [dimmed] is a row that cannot be added any more (the limit is reached).
 */
@Composable
fun ChoiceListRow(
    label: String,
    chosen: Boolean,
    multiple: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    dimmed: Boolean = false,
) {
    val select =
        if (multiple) {
            Modifier.toggleable(value = chosen, enabled = !dimmed, role = Role.Checkbox, onValueChange = { onClick() })
        } else {
            Modifier.selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            modifier
                .fillMaxWidth()
                .alpha(if (dimmed) Chooser.DISABLED_ALPHA else 1f)
                .then(select)
                .defaultMinSize(minHeight = ListRowHeight)
                .padding(vertical = 4.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(Chooser.TileIcon))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        ChooserBadge(chosen = chosen, multiple = multiple, error = false)
    }
}

/**
 * The window of a list of choices, as the welcome screens ask them: a heading with an optional [counter] ("2 of 3"),
 * a quiet line under it, the rows (which scroll when the page is short), and "Done" pinned below.
 */
@Composable
fun ChoiceListSheet(
    title: String,
    hint: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    counter: String? = null,
    content: @Composable () -> Unit,
) {
    AppSheet(onDismiss = onDone) {
        Column(modifier = modifier.padding(horizontal = Spacing.page)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (counter != null) {
                    Text(
                        counter,
                        style = SecondaryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            if (hint != null) {
                Text(hint, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.size(Spacing.s))
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = MAX_LIST_DP.dp).verticalScroll(rememberScrollState()),
            ) { content() }
            Spacer(Modifier.size(Spacing.m))
            PrimaryButton(stringResource(R.string.choice_done), onDone)
            Spacer(Modifier.size(Spacing.m))
        }
    }
}

/** A list taller than this scrolls inside the window, with "Done" still in view. */
private const val MAX_LIST_DP = 460
