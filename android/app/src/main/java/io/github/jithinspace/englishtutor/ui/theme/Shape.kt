package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val TutorShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp), // cards
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(28.dp), // sheets and dialogs
    )

/** Tutor bubble: 16 dp corners with a 4 dp corner at the top left, where the tutor "speaks" from. */
val TutorBubbleShape =
    RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)

/** Learner bubble: the small corner is at the top right. */
val LearnerBubbleShape =
    RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomEnd = 16.dp, bottomStart = 16.dp)

/** Chips and buttons are fully rounded. */
val PillShape = CircleShape
