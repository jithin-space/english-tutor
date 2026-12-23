package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** What Lily offered to show after her last reply: one tappable chip. Nothing opens until the learner taps. */
@Composable
internal fun ActionChipRow(
    chip: ActionChip,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.page, vertical = Spacing.s)
                // A screen reader hears that a shortcut appeared.
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        AssistChip(
            onClick = onClick,
            label = {
                Text(
                    stringResource(
                        when (chip) {
                            ActionChip.Progress -> R.string.chip_show_progress
                            ActionChip.Plan -> R.string.chip_show_plan
                        },
                    ),
                )
            },
            modifier = Modifier.heightIn(min = 48.dp),
        )
    }
}
