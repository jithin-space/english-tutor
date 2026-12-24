package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.components.neutralFieldColors
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private const val ERASE_WORD = "ERASE"

/** The word the learner must type before "Erase everything" turns on; capitals and spaces around it do not matter. */
internal fun isEraseWord(typed: String): Boolean = typed.trim().equals(ERASE_WORD, ignoreCase = true)

/** Erase everything (option A6): what goes, a field to type ERASE in, the button that stays off until then. */
@Composable
internal fun EraseSheet(
    onErase: () -> Unit,
    onKeep: () -> Unit,
) {
    var typed by remember { mutableStateOf("") }
    AppSheet(onDismiss = onKeep) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.l),
        ) {
            Text(
                stringResource(R.string.data_erase_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.data_erase_body),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                label = { Text(stringResource(R.string.data_erase_type)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = neutralFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = onErase,
                enabled = isEraseWord(typed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.data_erase_confirm)) }
            TextButton(
                onClick = onKeep,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.data_erase_keep)) }
        }
    }
}
