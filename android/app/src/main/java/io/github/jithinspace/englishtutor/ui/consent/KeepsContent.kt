package io.github.jithinspace.englishtutor.ui.consent

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.consent.KeepItem
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.data.consent.WhoSees
import io.github.jithinspace.englishtutor.data.consent.withTutor
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/** The picture for the server's icon name; a name this app does not know gets a plain "i". */
@DrawableRes
internal fun keepIcon(name: String): Int =
    when (name) {
        "mic" -> R.drawable.ic_microphone
        "chat" -> R.drawable.ic_chat_text
        "bars" -> R.drawable.ic_chart_bar
        "pencil" -> R.drawable.ic_pencil_simple
        "clock" -> R.drawable.ic_clock
        "plan" -> R.drawable.ic_calendar_check
        "person" -> R.drawable.ic_user
        "bulb" -> R.drawable.ic_lightbulb
        "star" -> R.drawable.ic_star
        "gear" -> R.drawable.ic_gear_six
        else -> R.drawable.ic_info
    }

/** The ten rows, one icon and short title each; with [details] the full sentence shows under the title. */
@Composable
internal fun KeepsList(
    keeps: Keeps,
    details: Boolean,
) {
    val tutor = tutorName()
    Column {
        keeps.items.forEach { KeepRow(it, tutor, details) }
    }
}

@Composable
private fun KeepRow(
    item: KeepItem,
    tutor: String,
    details: Boolean,
) {
    // One spoken line per row: the title, the sentence when it shows, and who else sees it.
    val sees =
        stringResource(if (item.operatorSees) R.string.keeps_row_operator else R.string.keeps_row_only_you)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = Spacing.s)
                .semantics(mergeDescendants = true) { stateDescription = sees },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) {
            Icon(
                painterResource(keepIcon(item.icon)),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f).padding(top = 8.dp)) {
            Text(
                item.title.withTutor(tutor),
                style = RowTitleStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (details) {
                Text(
                    item.text.withTutor(tutor),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** "Who sees it": the server's boxes, always on the page itself, then the "Always" line with a tick. */
@Composable
internal fun WhoSeesAndAlways(keeps: Keeps) {
    val tutor = tutorName()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        keeps.whoSees.forEach { WhoSeesBox(it, tutor) }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), modifier = Modifier.padding(top = Spacing.s)) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = TutorTheme.colors.success,
                modifier = Modifier.size(20.dp),
            )
            Text(
                alwaysLine(keeps.always.withTutor(tutor)),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun alwaysLine(text: String) =
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.keeps_always)) }
        append(" ")
        append(text.replaceFirstChar { it.lowercase() })
    }

@Composable
private fun WhoSeesBox(
    box: WhoSees,
    tutor: String,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Spacing.m)) {
            Text(box.title.withTutor(tutor), style = RowTitleStyle, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(Spacing.s / 2))
            Text(
                box.text.withTutor(tutor),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
