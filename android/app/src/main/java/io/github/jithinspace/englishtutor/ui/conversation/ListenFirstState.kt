package io.github.jithinspace.englishtutor.ui.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jithinspace.englishtutor.ui.guide.rememberTouchExploring
import io.github.jithinspace.englishtutor.ui.settings.ListenFirstViewModel

/** "Listen first" as the talk screen uses it: the Settings switch, ignored with TalkBack on (it needs the text). */
@Composable
internal fun rememberListenFirst(): Boolean {
    val on by hiltViewModel<ListenFirstViewModel>().enabled.collectAsStateWithLifecycle()
    return on && !rememberTouchExploring()
}
