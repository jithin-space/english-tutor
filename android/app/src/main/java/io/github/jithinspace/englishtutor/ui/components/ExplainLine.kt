package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** One line of an explanation: what the choice is called, what it does, and whether it is the one in use. */
data class ExplainLine(
    val name: String,
    val text: String,
    val inUse: Boolean = false,
)

/**
 * The "?" that sits right after a label: a 24 dp ring with a question mark and a 48 dp touch area. It opens an
 * [ExplainSheet] with [title], [lines] (or a single [body]) and one button, "Got it". [description] is what TalkBack
 * says ("Explain level").
 */
@Composable
fun ExplainButton(
    description: String,
    title: String,
    modifier: Modifier = Modifier,
    lines: List<ExplainLine> = emptyList(),
    body: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(Chooser.TouchTarget)
                .clickable(role = Role.Button) { open = true }
                .semantics { contentDescription = description },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(24.dp).border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        ) {
            Text(
                "?",
                style = Chooser.label(chosen = true),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (open) ExplainSheet(title, lines, body) { open = false }
}

/** The window the "?" opens: a title, one line per choice (the one in use marked), and "Got it". */
@Composable
fun ExplainSheet(
    title: String,
    lines: List<ExplainLine>,
    body: String?,
    onClose: () -> Unit,
) {
    AppSheet(onDismiss = onClose) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.m),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (body != null) {
                Text(body, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            lines.forEach { line -> ExplainRow(line) }
            PrimaryButton(stringResource(R.string.explain_got_it), onClose)
        }
    }
}

@Composable
private fun ExplainRow(line: ExplainLine) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Text(line.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold)
            if (line.inUse) {
                Text(
                    stringResource(R.string.explain_in_use),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(line.text, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
