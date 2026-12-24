package io.github.jithinspace.englishtutor.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.profile.isEnglishSound
import io.github.jithinspace.englishtutor.ui.components.neutralFieldColors
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/** What "Hear it" says: the typed spelling, or else the name itself when that is already English letters. */
fun spokenName(
    name: String,
    sound: String,
): String = sound.trim().ifEmpty { name.trim() }

/** True when the typed spelling, if any, is something the voice can say. */
fun soundIsAcceptable(sound: String): Boolean = sound.isBlank() || isEnglishSound(sound)

/**
 * "How does it sound?" with "Hear it" beside it (#278): an optional spelling in English letters, said by the tutor's
 * voice. The name itself stays as written. [name] is what is said when the field is empty.
 */
@Composable
fun NameSoundField(
    name: String,
    sound: String,
    hearing: HearState,
    onSoundChange: (String) -> Unit,
    onHear: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoken = spokenName(name, sound)
    val invalid = !soundIsAcceptable(sound)
    val canHear = hearing != HearState.Working && spoken.isNotEmpty() && isEnglishSound(spoken)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.Top,
            modifier = Modifier.height(IntrinsicSize.Min),
        ) {
            OutlinedTextField(
                value = sound,
                onValueChange = onSoundChange,
                label = { Text(stringResource(R.string.name_sound_label)) },
                isError = invalid,
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = neutralFieldColors(),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = { onHear(spoken) },
                enabled = canHear,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxHeight().heightIn(min = FIELD_HEIGHT),
            ) {
                Icon(painterResource(R.drawable.ic_speaker_high), contentDescription = null, Modifier.size(20.dp))
                Text(
                    stringResource(if (hearing == HearState.Working) R.string.name_hearing else R.string.name_hear),
                    modifier = Modifier.padding(start = Spacing.s),
                )
            }
        }
        Text(
            stringResource(hint(invalid, hearing)),
            style = SecondaryStyle,
            color =
                if (invalid ||
                    hearing.isProblem()
                ) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            modifier = Modifier.padding(horizontal = Spacing.l).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** The height of an outlined text field, so "Hear it" and the field share one height and one centre line. */
private val FIELD_HEIGHT = 56.dp

private fun HearState.isProblem(): Boolean = this != HearState.Idle && this != HearState.Working

private fun hint(
    invalid: Boolean,
    hearing: HearState,
): Int =
    when {
        invalid -> R.string.name_sound_invalid
        hearing == HearState.NotSpeakable -> R.string.name_hear_not_speakable
        hearing == HearState.LimitReached -> R.string.name_hear_limit
        hearing == HearState.Offline -> R.string.name_hear_offline
        hearing == HearState.Failed -> R.string.name_hear_failed
        else -> R.string.name_sound_hint
    }
