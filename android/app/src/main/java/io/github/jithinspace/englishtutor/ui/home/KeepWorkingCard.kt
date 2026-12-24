package io.github.jithinspace.englishtutor.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.KeepWorking
import io.github.jithinspace.englishtutor.data.KeepWorkingState
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Keep working on: Articles": one pattern, why Lily picked it, and "Practise: Articles" to start a talk about it. */
@Composable
internal fun KeepWorkingCard(
    focus: KeepWorking,
    onPractise: (String) -> Unit,
) {
    val eyebrow =
        when (focus.state) {
            KeepWorkingState.Working -> R.string.keep_eyebrow_working
            KeepWorkingState.CameBack -> R.string.keep_eyebrow_came_back
        }
    OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(
                stringResource(eyebrow).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Text(focus.title, style = RowTitleStyle)
            if (focus.why.isNotBlank()) {
                Text(focus.why, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            EdgeTextButton(onClick = { onPractise(focus.title) }) {
                Text(
                    stringResource(R.string.keep_practise, focus.title),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
