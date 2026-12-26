package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val ButtonHeight = 56.dp

/**
 * A question or a notice as a bottom sheet (instead of a dialog): title, one line, a filled 56 dp main button and,
 * when [quiet] is given, a quiet 56 dp outline button 12 dp under it. The action the learner just asked for and that
 * loses nothing is the main button; a hard-to-undo one leaves the safe choice as the main button. A tap outside
 * and Back call [onDismiss], which is the safe choice.
 */
@Composable
fun DecisionSheet(
    title: String,
    line: String?,
    main: String,
    onMain: () -> Unit,
    onDismiss: () -> Unit,
    quiet: String? = null,
    onQuiet: () -> Unit = {},
) {
    AppSheet(onDismiss) {
        Column(modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.l)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (!line.isNullOrBlank()) {
                Text(
                    line,
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.s),
                )
            }
            PrimaryButton(text = main, onClick = onMain, modifier = Modifier.padding(top = Spacing.l))
            if (quiet != null) {
                OutlinedButton(
                    onClick = onQuiet,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().heightIn(min = ButtonHeight).padding(top = 12.dp),
                ) {
                    Text(quiet, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
