package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.jithinspace.englishtutor.R

// Both families are variable fonts under the SIL Open Font License (see android/licenses/).
// minSdk is 26, which supports variable font axes.
@OptIn(ExperimentalTextApi::class)
private fun variable(
    resId: Int,
    weight: Int,
) = Font(
    resId = resId,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Body and UI text. */
val Figtree =
    FontFamily(
        variable(R.font.figtree, 400),
        variable(R.font.figtree, 500),
        variable(R.font.figtree, 600),
        variable(R.font.figtree, 700),
    )

/** Display text and the tutor's words. */
val Fraunces =
    FontFamily(
        variable(R.font.fraunces, 400),
        variable(R.font.fraunces, 500),
        variable(R.font.fraunces, 600),
    )

private fun figtree(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(fontFamily = Figtree, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private fun fraunces(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.SemiBold,
) = TextStyle(fontFamily = Fraunces, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

/** The tutor's spoken words: Fraunces 16, one step lighter than the headings so long text stays readable. */
val TutorTextStyle: TextStyle = fraunces(size = 16, line = 24, weight = FontWeight.Medium)

/** The learner's own words: Figtree 16. */
val LearnerTextStyle: TextStyle = figtree(size = 16, line = 24)

// Scale from the token sheet (sp / line height): display 28/34, title 20/26, body 16/24 (the minimum
// for reading text), label 14/20, caption 12/16.
val TutorTypography =
    Typography(
        displayLarge = fraunces(28, 34),
        displayMedium = fraunces(28, 34),
        displaySmall = fraunces(28, 34),
        headlineLarge = fraunces(28, 34),
        headlineMedium = fraunces(28, 34),
        headlineSmall = fraunces(20, 26),
        titleLarge = fraunces(20, 26),
        titleMedium = figtree(16, 24, FontWeight.SemiBold),
        titleSmall = figtree(14, 20, FontWeight.SemiBold),
        bodyLarge = figtree(16, 24),
        bodyMedium = figtree(16, 24),
        bodySmall = figtree(12, 16),
        labelLarge = figtree(14, 20, FontWeight.SemiBold),
        labelMedium = figtree(14, 20, FontWeight.SemiBold),
        labelSmall = figtree(12, 16),
    )
