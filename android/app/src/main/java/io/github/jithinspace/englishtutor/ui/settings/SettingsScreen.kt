package io.github.jithinspace.englishtutor.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.ConnectionResult
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.components.entrance
import io.github.jithinspace.englishtutor.ui.guide.PageVoicePill
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.NoteShape
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.tutorName

/**
 * The Settings tab, or with [firstRun] the full-screen "Connect" page shown until a server is saved.
 * The heading and fields scroll.
 */
@Composable
fun SettingsScreen(
    onSaved: () -> Unit,
    onBack: (() -> Unit)? = null,
    onOpenFeedback: () -> Unit = {},
    onOpenKeeps: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onSignedOut: () -> Unit = {},
    onOpenAdvanced: () -> Unit = {},
    onScanNewCode: () -> Unit = {},
    firstRun: Boolean = false,
    advanced: Boolean = false,
    viewModel: SettingsViewModel = hiltViewModel(),
    accountViewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val testing = state.status == ConnectionStatus.Testing
    val account by accountViewModel.state.collectAsStateWithLifecycle()
    // The address and the token: only on the first-run Connect page and in Advanced, never in Settings itself.
    val showFields = firstRun || advanced
    // Leaving the screen (tab switch or after saving) stops a pending success delay and clears the banner.
    // Rotation or a font change also disposes this, but the screen comes straight back: keep the test running.
    val activity = LocalContext.current.findActivity()
    DisposableEffect(Unit) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onLeft() }
    }
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.page),
    ) {
        if (onBack != null && !firstRun) {
            EdgeTextButton(onClick = onBack, modifier = Modifier.padding(top = Spacing.s)) {
                Icon(
                    painterResource(R.drawable.ic_arrow_left),
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(stringResource(R.string.welcome_back), style = SecondaryStyle)
            }
        } else {
            Spacer(Modifier.height(Spacing.xl))
        }
        if (firstRun) {
            Text(
                stringResource(R.string.connect_eyebrow),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(Spacing.s))
        }
        SettingsTitleRow(firstRun, advanced)
        if (showFields) {
            Spacer(Modifier.height(Spacing.s))
            Text(
                stringResource(if (firstRun) R.string.connect_intro else R.string.settings_advanced_intro),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.entrance(1),
            )
            Spacer(Modifier.height(Spacing.l))
            ConnectionFields(state, viewModel, firstRun, testing)
        } else {
            Spacer(Modifier.height(Spacing.l))
        }
        if (!showFields) {
            TutorRow(onOpenProfile)
            AccountSection(AccountPart.Who, onSignedOut)
            // One line at the top of the list; every row draws only the line under it.
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LinkRow(R.drawable.ic_user, stringResource(R.string.settings_your_profile), onOpenProfile)
            GroupTitle(R.string.settings_group_practice)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TalkModeRow()
            EarlyRepliesRow()
            ListenFirstRow()
            WordingTipsRow()
            GroupTitle(R.string.settings_group_look)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ThemeRow()
            LilySpeaksRow()
            GroupTitle(R.string.settings_group_help)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LinkRow(R.drawable.ic_chat_text, stringResource(R.string.settings_send_feedback), onOpenFeedback)
            LinkRow(R.drawable.ic_eye, stringResource(R.string.keeps_title), onOpenKeeps)
            DataSection(onErased = onSignedOut)
            AboutSection(
                advancedAvailable = account.loaded && account.displayName.isNullOrBlank(),
                onOpenAdvanced = onOpenAdvanced,
                onScanNewCode = onScanNewCode,
            )
            AccountSection(AccountPart.SignOut, onSignedOut)
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

/** The server address, the token, the test banner and the save buttons (first-run Connect page and Advanced). */
@Composable
private fun ConnectionFields(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    firstRun: Boolean,
    testing: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l), modifier = Modifier.entrance(2)) {
        UrlField(state, viewModel)
        TokenField(state, viewModel)
        ConnectionBanner(state.status)
        PrimaryButton(
            text =
                stringResource(
                    when {
                        testing -> R.string.settings_checking
                        firstRun -> R.string.connect_button
                        else -> R.string.settings_save_test
                    },
                ),
            onClick = viewModel::save,
            enabled = !state.loading && !testing,
        )
        if (!firstRun) {
            EdgeTextButton(onClick = viewModel::testOnly, enabled = !testing) {
                Text(stringResource(R.string.settings_test_only))
            }
        }
    }
}

/** The page title, with Lily's speaker beside it on the main Settings page. */
@Composable
private fun SettingsTitleRow(
    firstRun: Boolean,
    advanced: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(
                when {
                    firstRun -> R.string.connect_title
                    advanced -> R.string.settings_advanced_title
                    else -> R.string.settings_title
                },
            ),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f).semantics { heading() }.entrance(0),
        )
        // Settings is read only on a tap (#300): a page you work in should not talk by itself.
        if (!firstRun &&
            !advanced
        ) {
            PageVoicePill("settings", stringResource(R.string.voice_settings), autoRead = false)
        }
    }
}

/** A quiet group heading. Neutral, not rose: rose is for the one main action of a screen. */
@Composable
private fun GroupTitle(text: Int) {
    Text(
        stringResource(text).uppercase(),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.l, bottom = Spacing.s).semantics { heading() },
    )
}

/** Lily's face, her name and a hint that the row renames her (it opens the profile, where her name is set). */
@Composable
private fun TutorRow(onClick: () -> Unit) {
    val name = tutorName()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 88.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = Spacing.s),
    ) {
        LilyFace(72.dp, animate = false)
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = RowTitleStyle)
            Text(
                stringResource(R.string.settings_tutor_hint),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A row under the connection fields that opens another screen. */
@Composable
private fun LinkRow(
    icon: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = Spacing.s),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(label, style = RowTitleStyle, modifier = Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_caret_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun fieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    )

@Composable
private fun UrlField(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    OutlinedTextField(
        value = state.serverUrl,
        onValueChange = viewModel::onServerUrlChange,
        label = { Text(stringResource(R.string.settings_server_url)) },
        placeholder = { Text("https://tutor.example.org") },
        isError = state.urlInvalid,
        supportingText = { if (state.urlInvalid) Text(stringResource(R.string.settings_url_invalid)) },
        singleLine = true,
        enabled = !state.testing,
        shape = NoteShape,
        colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TokenField(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    OutlinedTextField(
        value = state.tokenInput,
        onValueChange = viewModel::onTokenChange,
        label = { Text(stringResource(R.string.settings_token)) },
        placeholder = {
            if (state.hasSavedToken) {
                Text(
                    state.tokenHint?.let { stringResource(R.string.settings_token_saved_ends, it) }
                        ?: stringResource(R.string.settings_token_saved),
                )
            }
        },
        isError = state.tokenMissing,
        supportingText = {
            when {
                state.tokenMissing -> Text(stringResource(R.string.settings_token_missing))
                state.hasSavedToken -> Text(stringResource(R.string.settings_token_keep))
            }
        },
        singleLine = true,
        enabled = !state.testing,
        shape = NoteShape,
        colors = fieldColors(),
        visualTransformation = if (state.tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            val canShow = state.tokenInput.isNotEmpty()
            val description =
                when {
                    !canShow -> R.string.settings_token_cannot_show
                    state.tokenVisible -> R.string.settings_hide_token
                    else -> R.string.settings_show_token
                }
            IconButton(onClick = viewModel::toggleTokenVisible, enabled = canShow) {
                Icon(
                    painterResource(if (state.tokenVisible) R.drawable.ic_eye_slash else R.drawable.ic_eye),
                    contentDescription = stringResource(description),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ConnectionBanner(status: ConnectionStatus) {
    val text =
        when (status) {
            ConnectionStatus.Idle -> return
            ConnectionStatus.Testing -> stringResource(R.string.settings_status_testing)
            is ConnectionStatus.Connected ->
                stringResource(if (status.saved) R.string.settings_status_saved else R.string.settings_status_ok)
            is ConnectionStatus.Failed -> stringResource(failureRes(status.result))
        }
    val isError = status is ConnectionStatus.Failed
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (isError) MaterialTheme.colorScheme.error else TutorTheme.colors.success,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
}

private fun failureRes(result: ConnectionResult): Int =
    when (result) {
        ConnectionResult.WrongAddress -> R.string.settings_error_address
        ConnectionResult.WrongToken -> R.string.settings_error_token
        ConnectionResult.NoNetwork -> R.string.settings_error_network
        ConnectionResult.Timeout -> R.string.settings_error_timeout
        is ConnectionResult.ServerError -> R.string.settings_error_server
        ConnectionResult.Connected -> R.string.settings_status_ok
    }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
