package io.github.jithinspace.englishtutor.ui.connect

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme

/**
 * The first-run page (#132): the server address and the invite code, typed. [onJoined] runs after the success
 * screen; [onUseToken] opens the owner's "I already have an access token" page.
 */
@Composable
fun ConnectScreen(
    onJoined: () -> Unit,
    onUseToken: () -> Unit,
    switching: Boolean = false,
    onCancelSwitch: () -> Unit = {},
    viewModel: ConnectViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onJoined() }
    var scanning by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = scanning) { scanning = false }
    if (scanning) {
        ScanScreen(
            onLink = {
                scanning = false
                viewModel.onScanned(it)
            },
            onClose = { scanning = false },
        )
        return
    }
    state.pending?.let { pending ->
        ConfirmJoin(
            pending = pending,
            switching = switching,
            onJoin = viewModel::confirmJoin,
            onCancel = { if (viewModel.cancelJoin()) scanning = true },
        )
    }
    val joined = state.status as? JoinStatus.Joined
    if (joined != null) {
        JoinedPanel(joined, onContinue = viewModel::onContinue)
        return
    }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Spacer(Modifier.height(Spacing.xl))
        if (switching) {
            TextButton(onClick = onCancelSwitch, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.account_cancel), style = SecondaryStyle)
            }
        }
        Text(
            stringResource(R.string.join_eyebrow),
            style = EyebrowStyle,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(if (switching) R.string.switch_title else R.string.join_title),
            style = DisplayStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }.entrance(0),
        )
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(if (switching) R.string.switch_body else R.string.join_body),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.entrance(1),
        )
        Spacer(Modifier.height(Spacing.l))
        val signedOut by viewModel.signedOutNotice.collectAsStateWithLifecycle()
        if (signedOut) SignedOutNotice()
        ScanButton(
            state.cameraDenied,
            onScan = { scanning = true },
            onDenied = viewModel::onCameraDenied,
            autoStart = switching,
        )
        Spacer(Modifier.height(Spacing.m))
        JoinForm(state, viewModel)
        Spacer(Modifier.height(Spacing.m))
        TextButton(onClick = onUseToken, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.join_have_token), style = SecondaryStyle)
        }
        Spacer(Modifier.height(Spacing.l))
    }
}

/** After a refused token (#132, section 7): calm, not an error colour; it is not the learner's mistake. */
@Composable
private fun SignedOutNotice() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.m).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(painterResource(R.drawable.ic_info), contentDescription = null, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.join_signed_out), style = SecondaryStyle)
    }
}

@Composable
private fun JoinForm(
    state: ConnectUiState,
    viewModel: ConnectViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.entrance(2)) {
        OutlinedTextField(
            value = state.address,
            onValueChange = viewModel::onAddressChange,
            enabled = !state.checking,
            label = { Text(stringResource(R.string.join_address)) },
            supportingText = {
                Text(
                    stringResource(
                        if (state.addressInvalid) R.string.join_address_invalid else R.string.join_address_help,
                    ),
                )
            },
            isError = state.addressInvalid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.code,
            onValueChange = viewModel::onCodeChange,
            enabled = !state.checking,
            label = { Text(stringResource(R.string.join_code)) },
            supportingText = { Text(stringResource(R.string.join_code_help)) },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { viewModel.join() }),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        JoinBanner(state)
        OutlinedButton(
            onClick = viewModel::join,
            enabled = state.canJoin,
            shape = PillShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(
                stringResource(if (state.checking) R.string.join_checking else R.string.join_button),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun JoinedPanel(
    joined: JoinStatus.Joined,
    onContinue: () -> Unit,
) {
    val name = joined.displayName
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .clickable(onClick = onContinue)
                .padding(horizontal = Spacing.page),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = TutorTheme.colors.success,
                modifier = Modifier.size(48.dp),
            )
            Text(
                stringResource(
                    if (name.isNullOrBlank()) R.string.join_done else R.string.join_done_name,
                    name.orEmpty(),
                ),
                style = DisplayStyle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                modifier = Modifier.semantics { heading() },
            )
            joined.tutorName?.takeIf { it.isNotBlank() }?.let {
                Text(stringResource(R.string.join_done_tutor, it), style = SecondaryStyle)
            }
        }
    }
}

/**
 * One tap before the phone is paired with a server (#142): the address comes from whatever QR code was scanned, so
 * the host is shown in full, and nothing is sent until "Join".
 */
@Composable
private fun ConfirmJoin(
    pending: PendingJoin,
    switching: Boolean,
    onJoin: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                if (switching) {
                    stringResource(R.string.switch_confirm_title)
                } else {
                    stringResource(R.string.join_confirm_title, pending.host)
                },
            )
        },
        text = {
            Text(
                if (switching) {
                    stringResource(R.string.switch_confirm_body, pending.host)
                } else {
                    stringResource(R.string.join_confirm_body)
                },
            )
        },
        confirmButton = {
            TextButton(onClick = onJoin, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (switching) R.string.switch_confirm_button else R.string.join_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.account_cancel))
            }
        },
    )
}
