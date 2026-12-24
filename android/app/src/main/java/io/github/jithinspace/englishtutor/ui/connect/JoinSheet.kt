package io.github.jithinspace.englishtutor.ui.connect

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.PrimaryButton
import io.github.jithinspace.englishtutor.ui.theme.DisplayStyle
import io.github.jithinspace.englishtutor.ui.theme.EyebrowStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing

private val SheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
private const val HOST_SIZE = 19

/**
 * One tap before the phone is paired with a server (#142), in Lilibo's own style: the address comes from whatever QR
 * code was scanned or typed, so the host is shown in full (it may wrap anywhere, never cut), and nothing is sent
 * until "Join". Back and a tap outside are Cancel. The same sheet confirms a switch to a new server.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun JoinSheet(
    pending: PendingJoin,
    switching: Boolean,
    onJoin: () -> Unit,
    onCancel: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onCancel,
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(horizontal = Spacing.page).navigationBarsPadding()) {
            Text(
                stringResource(if (switching) R.string.switch_confirm_title else R.string.join_sheet_title),
                style = DisplayStyle.copy(fontSize = 26.sp, lineHeight = 30.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Spacing.m))
            Text(
                stringResource(R.string.join_sheet_server),
                style = EyebrowStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                pending.host,
                style =
                    SecondaryStyle.copy(
                        fontSize = HOST_SIZE.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Spacing.m))
            Text(
                stringResource(if (switching) R.string.switch_sheet_body else R.string.join_sheet_body),
                style = SecondaryStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.l))
            PrimaryButton(
                text = stringResource(if (switching) R.string.switch_confirm_button else R.string.join_button),
                onClick = onJoin,
            )
            TextButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.account_cancel), style = SecondaryStyle, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(Spacing.s))
        }
    }
}
