package io.github.jithinspace.englishtutor.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.ActionChip
import io.github.jithinspace.englishtutor.ui.components.ChoiceSwitcher
import io.github.jithinspace.englishtutor.ui.components.ChoiceTile
import io.github.jithinspace.englishtutor.ui.components.ChooserHelper
import io.github.jithinspace.englishtutor.ui.components.LabelChip
import io.github.jithinspace.englishtutor.ui.components.TickBox
import io.github.jithinspace.englishtutor.ui.components.ToggleRow
import io.github.jithinspace.englishtutor.ui.components.ValueRow
import io.github.jithinspace.englishtutor.ui.theme.EnglishTutorTheme

/** The chooser components in their main states, with invented content only. */
@Composable
internal fun ChooserScreen(dark: Boolean) {
    EnglishTutorTheme(darkTheme = dark) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                ChooserHelper("Choose one")
                ChoiceSwitcher(listOf("5 min", "10 min", "15 min"), selected = 1, onSelect = {})
                ChoiceSwitcher(listOf("Scan", "Type"), selected = null, onSelect = {}, error = true)
                ChooserHelper("Choose one to continue", error = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ChoiceTile(true, {}, "Home life", Modifier.weight(1f), icon = R.drawable.ic_house)
                    ChoiceTile(false, {}, "Work", Modifier.weight(1f), icon = R.drawable.ic_chat_text)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ChoiceTile(true, {}, "Study", Modifier.weight(1f), icon = R.drawable.ic_flag, multiple = true)
                    ChoiceTile(false, {}, "Travel", Modifier.weight(1f), icon = R.drawable.ic_flag, multiple = true)
                }
                ChoiceTile(false, {}, "Work", Modifier.fillMaxWidth(), icon = R.drawable.ic_chat_text, error = true)
                ValueRow("Your level", value = "Level B1", onClick = {}, icon = R.drawable.ic_gear_six)
                ValueRow("Your level", value = null, onClick = {}, icon = R.drawable.ic_gear_six)
                TickBox(checked = true, onCheckedChange = {}, label = "I agree to the data use")
                TickBox(checked = false, onCheckedChange = {}, label = "I am 18 or older", error = true)
                ToggleRow(checked = true, onCheckedChange = {}, label = "Faster replies")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelChip("Articles")
                    ActionChip("Ordering coffee", onClick = {})
                }
            }
        }
    }
}
