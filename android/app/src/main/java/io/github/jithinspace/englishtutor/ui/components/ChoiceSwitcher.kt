package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

private val TrackHeight = 48.dp
private val PillHeight = 40.dp
private val TrackRadius = 24.dp

/**
 * A short switcher (2 to 4 options, one line each): one track, a pill with a tick on the chosen part. With nothing
 * chosen ([selected] null) no part looks chosen. [error] draws a red border on the track.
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
    Surface(
        shape = RoundedCornerShape(TrackRadius),
        color = scheme.surfaceVariant,
        border = if (error) BorderStroke(Chooser.BORDER_DP.dp, Chooser.error()) else null,
        modifier = modifier.fillMaxWidth().height(TrackHeight).alpha(if (enabled) 1f else Chooser.DISABLED_ALPHA),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.fillMaxWidth().padding(4.dp).selectableGroup(),
        ) {
            options.forEachIndexed { index, label ->
                val chosen = index == selected
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(PillHeight)
                            .background(
                                when {
                                    pressed -> TutorTheme.colors.pressedFill
                                    chosen -> scheme.onBackground
                                    else -> androidx.compose.ui.graphics.Color.Transparent
                                },
                                RoundedCornerShape(TrackRadius),
                            ).selectable(
                                selected = chosen,
                                enabled = enabled,
                                role = Role.RadioButton,
                                interactionSource = source,
                                indication = null,
                                onClick = { onSelect(index) },
                            ),
                ) {
                    if (chosen) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = scheme.background,
                            modifier = Modifier.padding(end = 4.dp).size(14.dp),
                        )
                    }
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
        }
    }
}
