package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.DecisionSheet
import io.github.jithinspace.englishtutor.ui.tabs.AvatarViewModel
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

/**
 * Who is signed in, and "Sign out" (or "Remove token" on an owner phone set up with a pasted token), after a
 * confirmation. [onSignedOut] goes to the Connect page.
 */
@Composable
internal fun AccountSection(
    part: AccountPart,
    onSignedOut: () -> Unit,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(state.signedOut) { if (state.signedOut && part == AccountPart.SignOut) onSignedOut() }
    if (!state.loaded) return
    val named = !state.displayName.isNullOrBlank()
    // The name the learner gave in their profile, as the avatar shows it; the invite's name only when it is empty.
    val profileName by hiltViewModel<AvatarViewModel>().name.collectAsStateWithLifecycle()
    val shownName = profileName.ifBlank { state.displayName.orEmpty() }
    if (part == AccountPart.Who) {
        Text(
            text =
                if (named) {
                    stringResource(R.string.account_signed_in_as, shownName)
                } else {
                    stringResource(R.string.account_signed_in_token)
                },
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = Spacing.l),
        )
        return
    }
    LinkListRow(
        label = stringResource(if (named) R.string.account_sign_out else R.string.account_remove_token),
        onClick = { confirming = true },
        chevron = false,
        muted = true,
        enabled = !state.signingOut,
    )
    if (confirming) {
        ConfirmSignOut(
            named = named,
            onConfirm = {
                confirming = false
                viewModel.signOut()
            },
            onCancel = { confirming = false },
        )
    }
}

@Composable
private fun ConfirmSignOut(
    named: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    DecisionSheet(
        title = stringResource(if (named) R.string.account_sign_out_title else R.string.account_remove_title),
        line = stringResource(if (named) R.string.account_sign_out_body else R.string.account_remove_body),
        // Signing out is hard to undo: the safe choice is the main button.
        main = stringResource(if (named) R.string.account_stay else R.string.account_stay_token),
        onMain = onCancel,
        onDismiss = onCancel,
        quiet = stringResource(if (named) R.string.account_sign_out else R.string.account_remove_token),
        onQuiet = onConfirm,
    )
}
