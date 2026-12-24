package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R

/** A chip that only shows something (a focus area, a strength): soft fill, no border, not tappable, never "chosen". */
@Composable
fun LabelChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.defaultMinSize(minHeight = 32.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(label, style = Chooser.label(chosen = false), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A chip that does something when tapped (a recent topic, a quick reply): outlined, with a small pencil. */
@Composable
fun ActionChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The chip is 36 dp; the touch area around it brings it to 48 dp.
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = Chooser.TouchTarget).clickable(role = Role.Button, onClick = onClick),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.defaultMinSize(minHeight = 36.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_pencil_simple),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Text(label, style = Chooser.label(chosen = false), color = MaterialTheme.colorScheme.onBackground)
            }
        }
    }
}
