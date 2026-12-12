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
    FontFamily(variable(400), variable(500), variable(600), variable(700))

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
val DisplayStyle = grotesk(34, 38, FontWeight.SemiBold, (-0.02).em)

/** The tutor's question. */
val TutorQuestionStyle = grotesk(24, 31, FontWeight.Medium)

/** The learner's own words. */
val LearnerWordsStyle = grotesk(18, 27)

/** List row title. */
val RowTitleStyle = grotesk(17, 22, FontWeight.SemiBold)

/** Secondary text. */
val SecondaryStyle = grotesk(15, 22)

/** Small caps heading above a section, in terracotta. Apply uppercase to the text itself. */
val EyebrowStyle = grotesk(13, 16, FontWeight.SemiBold, 0.08.em)

// Kept until the Practice screen is rebuilt (redesign part 3).
val TutorTextStyle: TextStyle = grotesk(18, 27, FontWeight.Medium)
val LearnerTextStyle: TextStyle = LearnerWordsStyle

// Scale from the token sheet (sp / line height). Body is never below 16, nothing below 12.
val TutorTypography =
    Typography(
        displayLarge = DisplayStyle,
        displayMedium = DisplayStyle,
        displaySmall = DisplayStyle,
        headlineLarge = grotesk(24, 30, FontWeight.SemiBold),
        headlineMedium = grotesk(24, 30, FontWeight.SemiBold),
        headlineSmall = grotesk(21, 26, FontWeight.SemiBold),
        titleLarge = grotesk(24, 30, FontWeight.SemiBold),
        titleMedium = RowTitleStyle,
        titleSmall = grotesk(14, 20, FontWeight.SemiBold),
        bodyLarge = LearnerWordsStyle,
        bodyMedium = grotesk(16, 24),
        bodySmall = SecondaryStyle,
        labelLarge = grotesk(14, 20, FontWeight.SemiBold),
        labelMedium = grotesk(14, 20, FontWeight.SemiBold),
        labelSmall = grotesk(12, 16),
    )
