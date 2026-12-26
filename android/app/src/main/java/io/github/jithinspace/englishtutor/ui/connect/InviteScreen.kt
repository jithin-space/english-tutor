package io.github.jithinspace.englishtutor.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.auth.IncomingInvite
import io.github.jithinspace.englishtutor.data.auth.JoinProblem
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val FACE_SIZE = 72.dp
private const val HOST_SIZE = 19

/**
 * The page an invite link opens (#268). The link is untrusted: this page shows the server in full and joins only
 * after the learner taps "Join". [incoming] hands over the link once; the view model keeps it after that.
 */
@Composable
fun InviteScreen(
    incoming: () -> IncomingInvite?,
    onJoined: () -> Unit,
    onClose: () -> Unit,
    onTypeInstead: () -> Unit,
    viewModel: ConnectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { incoming()?.let(viewModel::openInvite) }
    LaunchedEffect(state.done) { if (state.done) onJoined() }
    val joined = state.status as? JoinStatus.Joined
    val failed = (state.status as? JoinStatus.Failed)?.problem
    when {
        joined != null -> JoinedPanel(joined, onContinue = viewModel::onContinue)
        state.inviteBad || failed == JoinProblem.WrongCode || failed == JoinProblem.Expired ->
            InviteError(onTypeInstead = onTypeInstead, onClose = onClose)
        state.invite != null -> Invited(state, onJoin = viewModel::joinInvite, onNotNow = onClose)
    }
}

@Composable
private fun Invited(
    state: ConnectUiState,
    onJoin: () -> Unit,
    onNotNow: () -> Unit,
) {
    val invite = state.invite ?: return
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        ) {
            LilyFace(FACE_SIZE, animate = false)
            Text(
                stringResource(R.string.invite_title, tutorName()),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.l).semantics { heading() },
            )
            Text(
                stringResource(R.string.invite_line),
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.s),
            )
            Spacer(Modifier.height(Spacing.l))
            Text(
                stringResource(R.string.join_sheet_server),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                invite.host,
                style =
                    SecondaryStyle.copy(
                        fontSize = HOST_SIZE.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (state.inviteSwitch) R.string.switch_sheet_body else R.string.join_sheet_body),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.m),
            )
        }
        JoinBanner(state)
        PrimaryButton(
            text =
                stringResource(
                    when {
                        state.checking -> R.string.join_checking
                        state.cooldownSeconds > 0 -> R.string.join_try_again
                        else -> R.string.join_button
                    },
                ),
            onClick = onJoin,
            enabled = !state.checking && state.cooldownSeconds == 0,
        )
        EdgeTextButton(onClick = onNotNow, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.invite_not_now), style = SecondaryStyle)
        }
        Spacer(Modifier.height(Spacing.m))
    }
}

/** Screen 5b: a used or expired invite, or a link that is not an invite. Nothing else is said about why. */
@Composable
private fun InviteError(
    onTypeInstead: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
        ) {
            Text(
                stringResource(R.string.invite_error_title),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.invite_error_body),
                style = LearnerWordsStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.m),
            )
        }
        PrimaryButton(text = stringResource(R.string.invite_type_instead), onClick = onTypeInstead)
        EdgeTextButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.scan_close), style = SecondaryStyle)
        }
        Spacer(Modifier.height(Spacing.m))
    }
}
