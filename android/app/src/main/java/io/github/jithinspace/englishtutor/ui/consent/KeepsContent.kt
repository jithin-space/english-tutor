package io.github.jithinspace.englishtutor.ui.consent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.consent.KeepItem
import io.github.jithinspace.englishtutor.data.consent.Keeps
import io.github.jithinspace.englishtutor.data.consent.WhoSees
import io.github.jithinspace.englishtutor.data.consent.withTutor
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val ItemGap = 14.dp
private val SectionGap = 26.dp
private val AlwaysGap = 22.dp

/** The page title, 30 sp: a consent page is plain text, not a designed screen. */
@Composable
internal fun KeepsTitle() {
    Text(
        stringResource(R.string.keeps_title),
        style = DisplayStyle.copy(fontSize = 30.sp, lineHeight = 34.sp),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

/** The notice as plain text (#261): the ten things as numbered paragraphs, "Who sees it", then the "Always" line. */
@Composable
internal fun KeepsText(keeps: Keeps) {
    val tutor = tutorName()
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(ItemGap)) {
            keeps.items.forEachIndexed { index, item -> KeepParagraph(index + 1, item, tutor) }
        }
        Text(
            stringResource(R.string.keeps_who_sees),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = SectionGap, bottom = ItemGap).semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(ItemGap)) {
            keeps.whoSees.forEach { WhoSeesParagraph(it, tutor) }
        }
        Text(
            alwaysLine(keeps.always.withTutor(tutor)),
            style = paragraphStyle(),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = AlwaysGap),
        )
    }
}

@Composable
private fun paragraphStyle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp)

@Composable
private fun KeepParagraph(
    number: Int,
    item: KeepItem,
    tutor: String,
) {
    // One spoken line per item: the number and title, the sentence, and who else sees it.
    val sees =
        stringResource(if (item.operatorSees) R.string.keeps_row_operator else R.string.keeps_row_only_you)
    Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = sees }) {
        Text(
            "$number. ${item.title.withTutor(tutor)}",
            style = paragraphStyle().copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            item.text.withTutor(tutor),
            style = paragraphStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WhoSeesParagraph(
    box: WhoSees,
    tutor: String,
) {
    Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(
            box.title.withTutor(tutor),
            style = paragraphStyle().copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            box.text.withTutor(tutor),
            style = paragraphStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun alwaysLine(text: String) =
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.keeps_always)) }
        append(" ")
        append(text.replaceFirstChar { it.lowercase() })
    }

/** Space under the title, before the first paragraph. */
internal val TitleGap = Spacing.m
