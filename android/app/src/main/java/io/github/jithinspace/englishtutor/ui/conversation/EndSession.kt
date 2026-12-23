package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.SheetShape
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName
import kotlinx.coroutines.delay

/** After this long without a reply, "End session" becomes "Cancel and end". */
private const val STUCK_AFTER_MILLIS = 20_000L

/**
 * The "End session" button under the orb. It is never silently inert: while the tutor is replying it is
 * disabled with a caption, and after 20 s it offers "Cancel and end". Tapping it opens a confirm sheet.
 */
@Composable
internal fun EndSessionButton(
    state: ConversationUiState,
    onEnd: () -> Unit,
    onCancelAndEnd: () -> Unit,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    // Derived from when the wait began (kept in the view model), so turning the phone does not restart the 20 s.
    val since = state.sendingSinceMillis
    var stuck by remember(since) { mutableStateOf(since != null && monotonicMillis() - since >= STUCK_AFTER_MILLIS) }
    LaunchedEffect(since) {
        if (since != null && !stuck) {
            delay(maxOf(0L, STUCK_AFTER_MILLIS - (monotonicMillis() - since)))
            stuck = true
        }
    }
    val waiting = state.isSending && !stuck
    val enabled = state.phase == Phase.Active && !state.isRecording && !waiting
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // A clear outlined pill with strong contrast: the learner must be able to find it at a glance.
        OutlinedButton(
            onClick = { sheetOpen = true },
            enabled = enabled,
            shape = CircleShape,
            border =
                BorderStroke(
                    1.5.dp,
                    if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
                ),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(painterResource(R.drawable.ic_flag), contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(R.string.end_session),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        val caption =
            when {
                waiting -> stringResource(R.string.end_session_wait, tutorName())
                state.isSending -> stringResource(R.string.end_session_cancel_and_end)
                else -> null
            }
        caption?.let { Text(it, style = SecondaryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (sheetOpen) {
        EndSessionSheet(
            onConfirm = {
                sheetOpen = false
                if (state.isSending) onCancelAndEnd() else onEnd()
            },
            onDismiss = { sheetOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndSessionSheet(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = SheetShape) {
        Column(
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier.padding(horizontal = Spacing.page).navigationBarsPadding().padding(bottom = Spacing.m),
        ) {
            Text(
                stringResource(R.string.end_session_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.end_session_message),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PrimaryButton(stringResource(R.string.end_session_confirm), onClick = onConfirm)
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.keep_practising))
            }
        }
    }
}
