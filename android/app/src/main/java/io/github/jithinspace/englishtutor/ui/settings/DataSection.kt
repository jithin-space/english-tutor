package io.github.jithinspace.englishtutor.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.theme.RowTitleStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private const val EXPORT_NAME = "lilibo-export.json"

/** "Your data": save everything kept about me as a file, or erase it all. [onErased] goes to the Connect page. */
@Composable
internal fun DataSection(
    onErased: () -> Unit,
    viewModel: DataViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(state.erased) { if (state.erased) onErased() }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) {
                viewModel.export { json ->
                    withContext(Dispatchers.IO) {
                        try {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } != null
                        } catch (_: IOException) {
                            false
                        }
                    }
                }
            }
        }
    DataRow(R.drawable.ic_download, R.string.data_export, enabled = !state.busy) { picker.launch(EXPORT_NAME) }
    DataRow(R.drawable.ic_x, R.string.data_erase, enabled = !state.busy) { confirming = true }
    state.message?.let { message ->
        Text(
            stringResource(messageRes(message)),
            style = SecondaryStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Spacing.s).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.data_erase_title)) },
            text = { Text(stringResource(R.string.data_erase_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        viewModel.erase()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.data_erase_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.account_cancel))
                }
            },
        )
    }
}

private fun messageRes(message: DataMessage): Int =
    when (message) {
        DataMessage.ExportSaved -> R.string.data_export_saved
        DataMessage.ExportNotSaved -> R.string.data_export_not_saved
        DataMessage.ExportFailed -> R.string.data_export_failed
        DataMessage.EraseOffline -> R.string.data_erase_offline
        DataMessage.EraseOwner -> R.string.data_erase_owner
        DataMessage.EraseFailed -> R.string.data_erase_failed
    }

@Composable
private fun DataRow(
    icon: Int,
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = Spacing.s),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp))
        Text(stringResource(label), style = RowTitleStyle)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
