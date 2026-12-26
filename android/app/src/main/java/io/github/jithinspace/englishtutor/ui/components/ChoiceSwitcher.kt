package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

private val TrackHeight = 48.dp
private val PillHeight = 40.dp
private val TrackRadius = 24.dp

/**
 * A short switcher (2 to 4 options, one line each): one track, a filled pill on the chosen part. The chosen label is
 * also bold, so it reads without colour; there is no tick (ticks belong to lists). Every label keeps at least 16 dp
 * on both sides; the parts are equal when the longest label plus 32 dp fits, otherwise each is as wide as its label.
 * With nothing chosen ([selected] null) no part looks chosen. [error] draws a red border on the track.
 */
@Composable
fun ChoiceSwitcher(
    options: List<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Surface(
        shape = RoundedCornerShape(TrackRadius),
        color = scheme.surfaceVariant,
        border = if (error) BorderStroke(Chooser.BORDER_DP.dp, Chooser.error()) else null,
        modifier = modifier.fillMaxWidth().height(TrackHeight).alpha(if (enabled) 1f else Chooser.DISABLED_ALPHA),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
            // The bold label is the widest a label gets, so the widths are measured bold.
            val bold = Chooser.label(true)
            val widths =
                options.map {
                    with(density) {
                        measurer
                            .measure(it, bold, maxLines = 1)
                            .size.width
                            .toDp()
                    } +
                        LabelPadding * 2
                }
            val equal = widths.max() * options.size <= maxWidth
            Row(
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier.fillMaxWidth().selectableGroup(),
            ) {
                options.forEachIndexed { index, label ->
                    val position =
                        stringResource(
                            if (index == selected) R.string.switcher_selected_position else R.string.switcher_position,
                            index + 1,
                            options.size,
                        )
                    SwitcherPart(
                        label = label,
                        chosen = index == selected,
                        enabled = enabled,
                        position = position,
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(if (equal) 1f else widths[index].value),
                    )
                }
            }
        }
    }
}

private val LabelPadding = 16.dp

@Composable
private fun SwitcherPart(
    label: String,
    chosen: Boolean,
    enabled: Boolean,
    position: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier =
            modifier
                .height(PillHeight)
                .background(
                    when {
                        pressed -> TutorTheme.colors.pressedFill
                        chosen -> scheme.onBackground
                        else -> Color.Transparent
                    },
                    RoundedCornerShape(TrackRadius),
                ).selectable(
                    selected = chosen,
                    enabled = enabled,
                    role = Role.RadioButton,
                    interactionSource = source,
                    indication = null,
                    onClick = onClick,
                ).semantics { stateDescription = position }
                .padding(horizontal = LabelPadding),
    ) {
        Text(
            label,
            style = Chooser.label(chosen),
            color =
                if (chosen &&
                    !pressed
                ) {
                    scheme.background
                } else if (chosen) {
                    scheme.onBackground
                } else {
                    scheme.onSurfaceVariant
                },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
