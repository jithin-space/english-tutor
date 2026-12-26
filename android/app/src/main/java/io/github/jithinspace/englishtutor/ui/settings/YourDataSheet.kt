package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.AppSheet
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** "Your data": Download my data and Erase everything in one pop-up. Erase keeps its own confirmation sheet. */
@Composable
internal fun YourDataSheet(
    onErased: () -> Unit,
    onClose: () -> Unit,
) {
    AppSheet(onDismiss = onClose) {
        Column(modifier = Modifier.padding(horizontal = Spacing.page).padding(bottom = Spacing.m)) {
            Text(
                stringResource(R.string.settings_row_data),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.settings_data_intro),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = Spacing.s),
            )
            DataSection(onErased)
            Text(
                stringResource(R.string.settings_data_erase_note),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.m),
            )
        }
    }
}
