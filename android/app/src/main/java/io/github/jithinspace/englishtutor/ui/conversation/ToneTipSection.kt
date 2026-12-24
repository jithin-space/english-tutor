package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ToneTip
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * "A small tip" (#265), below the next step: words only, never a score. A label, a title, why, one tiny example,
 * the line "I can only read your words, not how they sound", and two quiet choices. Shown only when the server
 * sends a tip; gone after "Not for me"; after "Practise this" it says the plan has it.
 */
@Composable
internal fun ToneTipSection(
    tip: ToneTip,
    actions: TipActions,
) {
    if (actions.answer == TipAnswer.Dismissed) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SectionEyebrow(stringResource(R.string.tip_eyebrow))
        OutlinedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.padding(Spacing.m)) {
                TipTitle(tip)
                Text(tip.why, style = MaterialTheme.typography.bodyLarge)
                TipExample(tip)
                Text(tip.note, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (actions.answer == TipAnswer.Practising) {
                    Text(stringResource(R.string.tip_in_plan), style = RowTitleStyle)
                } else {
                    TipButtons(tip.kind, actions)
                }
            }
        }
    }
}

@Composable
private fun TipTitle(tip: ToneTip) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Icon(
            painterResource(R.drawable.ic_chat_text),
            contentDescription = null,
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
        )
        Column {
            Text(
                stringResource(R.string.tip_label).uppercase(),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(tip.title, style = RowTitleStyle)
        }
    }
}

@Composable
private fun TipExample(tip: ToneTip) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(Spacing.m)
                .semantics(mergeDescendants = true) {},
    ) {
        if (tip.insteadOf.isNotBlank()) {
            Text(
                stringResource(R.string.tip_instead_of, tip.insteadOf),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.tip_try, tip.example),
            style = SecondaryStyle,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TipButtons(
    kind: String,
    actions: TipActions,
) {
    if (actions.problem) {
        Text(stringResource(R.string.tip_failed), style = SecondaryStyle, color = MaterialTheme.colorScheme.error)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { actions.onNotForMe(kind) },
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.tip_not_for_me), color = MaterialTheme.colorScheme.onSurface)
        }
        OutlinedButton(
            onClick = { actions.onPractise(kind) },
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.tip_practise), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
