package io.github.jithinspace.englishtutor.ui.welcome

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.ui.components.Chooser
import io.github.jithinspace.englishtutor.ui.theme.LearnerWordsStyle
import io.github.jithinspace.englishtutor.ui.theme.SecondaryStyle
import io.github.jithinspace.englishtutor.ui.theme.Spacing
import io.github.jithinspace.englishtutor.ui.theme.tutorName

private val MicCircle = 112.dp
private val RowIconCircle = 36.dp
private const val HIDE_MIC_BELOW_DP = 321
private const val HIDE_MIC_ABOVE_SCALE = 1.3f

/**
 * The last welcome page (join-flow spec 4d): a mic in a circle (hidden on a very narrow screen or with large text),
 * three rows with an icon each, and the line about changing answers later. The tutor's chosen name is used in row 3.
 */
@Composable
internal fun GuideStep(eyebrow: String) {
    val configuration = LocalConfiguration.current
    StepHeader(eyebrow, stringResource(R.string.welcome_guide_title), null)
    if (configuration.screenWidthDp >= HIDE_MIC_BELOW_DP && configuration.fontScale <= HIDE_MIC_ABOVE_SCALE) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.l),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(MicCircle).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ) {
                Icon(
                    painterResource(R.drawable.ic_microphone),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(44.dp),
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Chooser.TileGap)) {
        GuideRow(R.drawable.ic_microphone, stringResource(R.string.welcome_guide_1))
        GuideRow(R.drawable.ic_arrow_right, stringResource(R.string.welcome_guide_2))
        GuideRow(R.drawable.ic_chat_text, stringResource(R.string.welcome_guide_3, tutorName()))
    }
    Spacer(Modifier.size(Spacing.l))
    Text(
        stringResource(R.string.welcome_guide_later),
        style = SecondaryStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** One row of the guide: a 36 dp icon circle, 12 dp gap, the text starting at 72 dp. */
@Composable
private fun GuideRow(
    @DrawableRes icon: Int,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(RowIconCircle).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(text, style = LearnerWordsStyle, color = MaterialTheme.colorScheme.onBackground)
    }
}
