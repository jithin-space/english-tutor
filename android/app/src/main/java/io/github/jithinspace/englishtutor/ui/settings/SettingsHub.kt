package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.tabs.AvatarViewModel
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val Portrait = 44.dp

/**
 * Settings as one list (26 Dec): the learner and the tutor on top, then the switches that change one thing each, the
 * two settings that open a short pop-up (Talk button, Theme), Your data, Feedback, Privacy and about, and Sign out
 * last. Every setting is one tap away.
 */
@Composable
internal fun SettingsHub(
    onOpenProfile: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignedOut: () -> Unit,
) {
    var data by remember { mutableStateOf(false) }
    Column {
        LearnerRow(onOpenProfile)
        TutorRow(onOpenProfile)
        EarlyRepliesRow()
        ListenFirstRow()
        WordingTipsRow()
        TalkModeRow()
        ThemeRow()
        LinkListRow(stringResource(R.string.settings_row_data), onClick = { data = true })
        LinkListRow(stringResource(R.string.settings_row_feedback), onClick = onOpenFeedback)
        LinkListRow(stringResource(R.string.settings_row_about), onClick = onOpenAbout)
        AccountSection(AccountPart.SignOut, onSignedOut)
    }
    if (data) YourDataSheet(onErased = onSignedOut, onClose = { data = false })
}

/** The learner's initial and name; a tap opens Your profile. */
@Composable
private fun LearnerRow(onClick: () -> Unit) {
    val name by hiltViewModel<AvatarViewModel>().name.collectAsStateWithLifecycle()
    PersonRow(
        onClick = onClick,
        start = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(Portrait).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                Text(name.take(1).uppercase().ifBlank { "?" }, fontWeight = FontWeight.ExtraBold)
            }
        },
        title = name.ifBlank { stringResource(R.string.settings_your_profile) },
        subtitle = stringResource(R.string.settings_learner_sub),
        end = {
            Icon(
                painterResource(R.drawable.ic_caret_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        },
    )
}

/** The tutor's face and name; "Rename" opens the profile, where the name is set. */
@Composable
private fun TutorRow(onClick: () -> Unit) {
    PersonRow(
        onClick = onClick,
        start = { LilyFace(Portrait, animate = false) },
        title = tutorName(),
        subtitle = stringResource(R.string.settings_tutor_role),
        end = { Text(stringResource(R.string.settings_rename), fontWeight = FontWeight.ExtraBold) },
    )
}
