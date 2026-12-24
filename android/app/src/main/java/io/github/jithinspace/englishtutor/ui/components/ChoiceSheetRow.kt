package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * A long list of choices behind one row (choosers spec, #317): a [ValueRow] with the current value, which opens a
 * window of [ChoiceTile]s. Choosing closes the window. [selected] null shows "Choose", never a value that only looks
 * real; choosing the chosen one again clears it when [clearable] is true.
 */
@Composable
fun <T> ChoiceSheetRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    clearable: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    ValueRow(
        label = label,
        value = options.firstOrNull { it.first == selected }?.second,
        onClick = { open = true },
        modifier = modifier,
    )
    if (open) {
        AppSheet(onDismiss = { open = false }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.page),
            ) {
                Text(label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                options.forEach { (value, text) ->
                    ChoiceTile(
                        selected = value == selected,
                        onClick = {
                            onSelect(if (clearable && value == selected) null else value)
                            open = false
                        },
                        label = text,
                    )
                }
            }
        }
    }
}
