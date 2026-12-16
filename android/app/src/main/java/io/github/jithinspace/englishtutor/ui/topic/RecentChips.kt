package io.github.jithinspace.englishtutor.ui.topic

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val ChipShape = RoundedCornerShape(percent = 50)
private val Target = 48.dp

/** Up to five topics from earlier sessions: tap one to fill the field, or remove it from the phone. */
@Composable
internal fun RecentChips(
    recent: List<String>,
    onPick: (String) -> Unit,
    onForget: (String) -> Unit,
) {
    if (recent.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.padding(top = Spacing.s)) {
        Text(
            text = stringResource(R.string.topic_recent).uppercase(),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        recent.forEach { topic -> RecentChip(topic, onPick = { onPick(topic) }, onForget = { onForget(topic) }) }
    }
}

@Composable
private fun RecentChip(
    topic: String,
    onPick: () -> Unit,
    onForget: () -> Unit,
) {
    val remove = stringResource(R.string.topic_remove, topic)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = Target)
                .background(MaterialTheme.colorScheme.surface, ChipShape)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), ChipShape),
    ) {
        Text(
            text = topic,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = Target)
                    .clickable(role = Role.Button, onClick = onPick)
                    .padding(start = Spacing.l, top = Spacing.s, bottom = Spacing.s)
                    .semantics { contentDescription = topic },
        )
        IconButton(onClick = onForget, modifier = Modifier.widthIn(min = Target).size(Target)) {
            Icon(painterResource(R.drawable.ic_x), contentDescription = remove, modifier = Modifier.size(16.dp))
        }
    }
}
