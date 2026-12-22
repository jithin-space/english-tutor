package io.github.jithinspace.englishtutor.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.jithinspace.englishtutor.R

/** The tutor's real name, once the server has said it; null until then. */
val LocalTutorName = compositionLocalOf<String?> { null }

/** The name to show for the tutor: the server's, else the built-in default. */
@Composable
fun tutorName(): String = LocalTutorName.current ?: stringResource(R.string.default_tutor_name)
