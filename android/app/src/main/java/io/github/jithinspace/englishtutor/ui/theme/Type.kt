package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R

// Schibsted Grotesk is the only font: a variable font under the SIL Open Font License
// (android/licenses/). minSdk is 26, which supports variable font axes.
@OptIn(ExperimentalTextApi::class)
private fun variable(weight: Int) =
    Font(
        resId = R.font.schibsted_grotesk,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )

val SchibstedGrotesk =
    FontFamily(variable(400), variable(500), variable(600), variable(700), variable(800))

private fun grotesk(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
    tracking: TextUnit = TextUnit.Unspecified,
) = TextStyle(
    fontFamily = SchibstedGrotesk,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking,
)

/** Home title and the summary focus line. */
val DisplayStyle = grotesk(34, 36, FontWeight.ExtraBold, (-0.035).em)

/** What Lily says before her last sentence, and the whole reply while it is still arriving or waiting. */
val ReplyLeadStyle = grotesk(17, 26)

/** The tutor's whole reply on Practice: one style from the first word to the question (no big or bold last line). */
val MayaTextStyle = grotesk(16, 24)

/** "Lily is getting ready". */
val GettingReadyStyle = grotesk(21, 26)

/** The main button's label. */
val ButtonLabelStyle = grotesk(17, 22, FontWeight.Bold)

/** The learner's own words. */
val LearnerWordsStyle = grotesk(17, 26)

/** List row title. */
val RowTitleStyle = grotesk(17, 22, FontWeight.SemiBold)

/** Secondary text. */
val SecondaryStyle = grotesk(15, 22)

/** Small caps heading above a section, in the accent colour. Apply uppercase to the text itself. */
val EyebrowStyle = grotesk(12, 16, FontWeight.ExtraBold, 0.1.em)

// Scale from the token sheet (sp / line height). Body is never below 16, nothing below 12.
val TutorTypography =
    Typography(
        displayLarge = DisplayStyle,
        displayMedium = DisplayStyle,
        displaySmall = DisplayStyle,
        headlineLarge = grotesk(30, 32, FontWeight.Bold),
        headlineMedium = grotesk(24, 30, FontWeight.Bold),
        headlineSmall = grotesk(21, 26, FontWeight.SemiBold),
        titleLarge = grotesk(30, 32, FontWeight.Bold),
        titleMedium = RowTitleStyle,
        titleSmall = grotesk(13, 18, FontWeight.SemiBold),
        bodyLarge = LearnerWordsStyle,
        bodyMedium = grotesk(16, 24),
        bodySmall = SecondaryStyle,
        labelLarge = grotesk(15, 20, FontWeight.Bold),
        labelMedium = grotesk(13, 18, FontWeight.SemiBold),
        labelSmall = grotesk(12, 16),
    )
