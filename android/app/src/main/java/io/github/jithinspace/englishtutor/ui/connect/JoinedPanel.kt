package io.github.jithinspace.englishtutor.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.guide.GuideClip
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.guide.GuidePillRow
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val FACE_SIZE = 120.dp

/**
 * "You're in, <name>": the tutor's face, the welcome in the middle of the space above the button, and Continue
 * pinned at the bottom. It never moves on by itself: a slow reader, or TalkBack, must not be hurried.
 */
@Composable
internal fun JoinedPanel(
    joined: JoinStatus.Joined,
    onContinue: () -> Unit,
) {
    val name = joined.displayName
    val tutor = joined.tutorName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.default_tutor_name)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        GuidePillRow(GuideClip("youre_in"))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            LilyFace(FACE_SIZE, animate = false)
            Text(
                stringResource(
                    if (name.isNullOrBlank()) R.string.join_done else R.string.join_done_name,
                    name.orEmpty(),
                ),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.l).semantics { heading() },
            )
            Text(
                stringResource(R.string.join_done_tutor_line, tutor),
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.s),
            )
            Text(
                stringResource(R.string.join_done_next),
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        PrimaryButton(text = stringResource(R.string.join_continue), onClick = onContinue)
        androidx.compose.foundation.layout
            .Spacer(Modifier.padding(bottom = Spacing.l))
    }
}
