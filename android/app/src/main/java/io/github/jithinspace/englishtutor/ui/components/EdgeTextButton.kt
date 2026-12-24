package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val InnerPadding = 12.dp

/**
 * A text button that sits on the page margin: Material pads its text by 12 dp, so the button is moved that far
 * outwards, and its words line up with everything else. Use [atRight] for a button on the right margin.
 */
@Composable
fun EdgeTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    atRight: Boolean = false,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.offset(x = if (atRight) InnerPadding else -InnerPadding).heightIn(min = 48.dp),
        content = content,
    )
}
