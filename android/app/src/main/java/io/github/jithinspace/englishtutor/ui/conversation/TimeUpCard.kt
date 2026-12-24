package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.ButtonLabelStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * The calm card when the time is up (#188), in place of the talk button: the talk stays visible above it. Offered
 * once: "Keep going: 5 more minutes" is the one main button, "Finish and see my summary" a quiet outlined one. After
 * the extra time only "See my summary" is left. No sound, no buzz.
 */
@Composable
internal fun TimeUpCard(
    extended: Boolean,
    onKeepGoing: () -> Unit,
    onFinish: () -> Unit,
) {
    OutlinedCard(
        shape = RoundedCornerShape(20.dp),
        modifier =
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page, vertical = Spacing.m)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            modifier = Modifier.padding(Spacing.m),
        ) {
            Text(
                stringResource(if (extended) R.string.time_up_done_title else R.string.time_up_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(if (extended) R.string.time_up_done_body else R.string.time_up_body),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!extended) PrimaryButton(stringResource(R.string.time_up_keep), onKeepGoing)
            OutlinedButton(
                onClick = onFinish,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(
                    stringResource(if (extended) R.string.time_up_summary else R.string.time_up_finish),
                    style = ButtonLabelStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
