package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.tabs.AvatarViewModel
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val CardRadius = 16.dp
private val IconCircle = 40.dp
private const val STACK_ABOVE_SCALE = 1.3f

/**
 * Settings fits one screen (option A): the tutor, the learner's profile, four tiles that each open a short page, and
 * Sign out last. The tutor's name is changed in the profile, which both cards open.
 */
@Composable
internal fun SettingsHub(
    onOpenProfile: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onSignedOut: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        TutorCard(onOpenProfile)
        ProfileCard(onOpenProfile)
        val stacked = LocalConfiguration.current.fontScale > STACK_ABOVE_SCALE
        if (stacked) {
            SettingsPage.entries.forEach { Tile(it, { onOpenPage(it) }, Modifier.fillMaxWidth()) }
        } else {
            SettingsPage.entries.chunked(2).forEach { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                ) {
                    pair.forEach { Tile(it, { onOpenPage(it) }, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        AccountSection(AccountPart.SignOut, onSignedOut)
    }
}

@Composable
private fun SettingsCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(CardRadius),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.clickable(role = Role.Button, onClick = onClick),
    ) { content() }
}

/** The tutor's face and name; "Rename" opens the profile, where the name is set. */
@Composable
private fun TutorCard(onClick: () -> Unit) {
    SettingsCard(onClick, Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(Spacing.l),
        ) {
            LilyFace(56.dp, animate = false)
            Column(modifier = Modifier.weight(1f)) {
                Text(tutorName(), style = RowTitleStyle)
                Text(
                    stringResource(R.string.settings_tutor_role),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(stringResource(R.string.settings_rename), fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** The learner's initial and name, and what the profile holds. */
@Composable
private fun ProfileCard(onClick: () -> Unit) {
    val name by hiltViewModel<AvatarViewModel>().name.collectAsStateWithLifecycle()
    SettingsCard(onClick, Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(Spacing.l),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(IconCircle).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                Text(name.take(1).uppercase().ifBlank { "?" }, fontWeight = FontWeight.ExtraBold)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(name.ifBlank { stringResource(R.string.settings_your_profile) }, style = RowTitleStyle)
                Text(
                    stringResource(R.string.settings_profile_hint),
                    style = SecondaryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painterResource(R.drawable.ic_caret_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun Tile(
    page: SettingsPage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsCard(onClick, modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(Spacing.l).semantics(mergeDescendants = true) {},
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(IconCircle).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                Icon(
                    painterResource(page.icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(stringResource(page.title), style = RowTitleStyle, modifier = Modifier.padding(top = Spacing.s))
            Text(
                stringResource(page.hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
