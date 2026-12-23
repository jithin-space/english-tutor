package io.github.jithinspace.englishtutor.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.tabs.AvatarViewModel
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = !state.signingOut, role = Role.Button) { confirming = true }
                .padding(vertical = Spacing.s),
    ) {
        Icon(painterResource(R.drawable.ic_sign_out), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(
            stringResource(if (named) R.string.account_sign_out else R.string.account_remove_token),
            style = RowTitleStyle,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(if (named) R.string.account_sign_out_title else R.string.account_remove_title)) },
        text = { Text(stringResource(if (named) R.string.account_sign_out_body else R.string.account_remove_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (named) R.string.account_sign_out else R.string.account_remove_token))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.account_cancel))
            }
        },
    )
}
