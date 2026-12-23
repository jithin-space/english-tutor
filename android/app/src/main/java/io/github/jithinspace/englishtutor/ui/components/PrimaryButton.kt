package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.ui.theme.ButtonLabelStyle
import io.github.jithinspace.englishtutor.ui.theme.Motion
import io.github.jithinspace.englishtutor.ui.theme.PillShape
import io.github.jithinspace.englishtutor.ui.theme.TutorTheme
import io.github.jithinspace.englishtutor.ui.theme.rememberReduceMotion

/** The one main action on a screen: accent pill, 56 dp high (or taller with large text), full width. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduceMotion = rememberReduceMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) Motion.PRESS_SCALE else 1f,
        animationSpec = Motion.press(),
        label = "press",
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = PillShape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (pressed) TutorTheme.colors.primaryPressed else MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
    ) {
        Text(text, style = ButtonLabelStyle, textAlign = TextAlign.Center)
    }
}
