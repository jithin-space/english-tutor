package io.github.jithinspace.englishtutor.ui.connect

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import io.github.jithinspace.englishtutor.ui.components.EdgeTextButton
import io.github.jithinspace.englishtutor.ui.components.LilyFace
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.settings.TapCounter
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val FACE_SIZE = 64.dp
private const val SHORT_SCREEN_DP = 700
private const val QUIET_TAPS_FROM = 3
private const val DASH_ON = 18f
private const val DASH_OFF = 14f

/**
 * The first-run page (#267): Scan | Type, one at a time, and "Join" pinned at the bottom. [onJoined] runs after
 * "Continue" on the "You're in" page; [onUseToken] opens the owner's access-token page, reached by tapping the
 * version number seven times (it is for the person who runs the server, not for learners).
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
        JoinSheet(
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
    JoinPage(
        state = state,
        viewModel = viewModel,
        switching = switching,
        onScan = { scanning = true },
        onCancelSwitch = onCancelSwitch,
        onUseToken = onUseToken,
    )
}

@Composable
private fun JoinPage(
    state: ConnectUiState,
    viewModel: ConnectViewModel,
    switching: Boolean,
    onScan: () -> Unit,
    onCancelSwitch: () -> Unit,
    onUseToken: () -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(JoinMode.Scan) }
    // "Scan a new code" in Settings opens the camera at once, once.
    var autoScan by rememberSaveable { mutableStateOf(switching) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val roomForFace = LocalConfiguration.current.screenHeightDp >= SHORT_SCREEN_DP && !keyboardOpen
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.page),
    ) {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (switching) {
                EdgeTextButton(onClick = onCancelSwitch) {
                    Text(stringResource(R.string.account_cancel), style = SecondaryStyle)
                }
            } else {
                Spacer(Modifier.height(Spacing.l))
            }
            if (roomForFace && !switching) {
                LilyFace(FACE_SIZE, animate = false)
                Spacer(Modifier.height(Spacing.m))
            }
            JoinHeader(switching)
            Spacer(Modifier.height(Spacing.l))
            val signedOut by viewModel.signedOutNotice.collectAsStateWithLifecycle()
            if (signedOut) SignedOutNotice()
            JoinModeSwitch(mode, onSelect = { mode = it })
            Spacer(Modifier.height(Spacing.l))
            if (mode == JoinMode.Scan) {
                ScanView()
            } else {
                TypeView(state, viewModel)
            }
        }
        if (mode == JoinMode.Scan) {
            ScanButton(
                onScan = onScan,
                onDenied = {
                    viewModel.onCameraDenied()
                    mode = JoinMode.Type
                },
                autoStart = autoScan,
                onAutoStarted = { autoScan = false },
            )
        } else {
            PrimaryButton(
                text = stringResource(if (state.checking) R.string.join_checking else R.string.join_button),
                onClick = viewModel::join,
                enabled = state.canJoin,
            )
        }
        VersionLine(onUseToken)
    }
}

@Composable
private fun JoinHeader(switching: Boolean) {
    Text(
        stringResource(R.string.join_eyebrow),
        style = EyebrowStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.s))
    Text(
        stringResource(if (switching) R.string.switch_title else R.string.join_title),
        style = DisplayStyle,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Spacing.s))
    Text(
        stringResource(if (switching) R.string.switch_body else R.string.join_body),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** What the camera will look for, in a dashed frame; the button that opens it is pinned at the bottom. */
@Composable
private fun ScanView() {
    val line = MaterialTheme.colorScheme.outline
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH_ON, DASH_OFF))
                    drawRoundRect(
                        line,
                        size = Size(size.width, size.height),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx(), pathEffect = dashes),
                    )
                }.padding(Spacing.l),
    ) {
        Icon(painterResource(R.drawable.ic_qr_code), contentDescription = null, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(Spacing.s))
        Text(
            stringResource(R.string.join_scan_frame),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeView(
    state: ConnectUiState,
    viewModel: ConnectViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        if (state.cameraDenied) CameraOff()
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
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { viewModel.join() }),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        JoinBanner(state)
    }
}

/**
 * A small version line at the bottom. Seven quick taps open the access-token page for the person who runs the
 * server; from the third tap a quiet line says how many are left.
 */
@Composable
private fun VersionLine(onUseToken: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.versionName() }
    val taps = remember { TapCounter() }
    var left by remember { mutableIntStateOf(0) }
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        EdgeTextButton(
            onClick = {
                if (taps.tap(System.currentTimeMillis())) {
                    left = 0
                    onUseToken()
                } else {
                    left = if (TapCounter.REQUIRED_TAPS - taps.tapsLeft >= QUIET_TAPS_FROM) taps.tapsLeft else 0
                }
            },
        ) {
            Text(
                if (left > 0) {
                    stringResource(R.string.join_version_more, left)
                } else {
                    stringResource(R.string.join_version, version)
                },
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun android.content.Context.versionName(): String =
    runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()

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
