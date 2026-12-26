package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * A short pop-up list: a title and one row per choice, the chosen one ticked and bold. One tap chooses and closes.
 * Used for settings that have a few fixed values (Talk button, Theme).
 */
@Composable
fun <T> PickSheet(
    title: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.m),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = Spacing.s).semantics { heading() },
            )
            options.forEach { (value, label) ->
                val chosen = value == selected
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = chosen, role = Role.RadioButton) {
                                onPick(value)
                                onDismiss()
                            }.defaultMinSize(minHeight = 52.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    if (chosen) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
