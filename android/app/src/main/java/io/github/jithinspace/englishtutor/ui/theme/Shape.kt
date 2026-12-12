package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Page padding and the golden spacing steps (8, 13, 21, 34) from the token sheet. */
object Spacing {
    val page = 24.dp
    val s = 8.dp
    val m = 13.dp
    val l = 21.dp
    val xl = 34.dp
}

val TutorShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp), // notes and fields
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(28.dp), // sheets and dialogs
    )

/** Sheet top corners. */
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Notes and fields. */
val NoteShape = RoundedCornerShape(12.dp)

// Kept until the Practice screen is rebuilt (redesign part 3); the new design has no bubbles.
val TutorBubbleShape = RoundedCornerShape(12.dp)
val LearnerBubbleShape = RoundedCornerShape(12.dp)

/** Buttons are pills. */
val PillShape = CircleShape
