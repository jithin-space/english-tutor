package io.github.jithinspace.englishtutor.ui.conversation

import io.github.jithinspace.englishtutor.data.TutorRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tells the server how long the learner waited, from sending the recording to the reply's first sound.
 * It runs on its own and is dropped if it fails: it must never hold up or break a turn.
 */
internal fun CoroutineScope.reportFirstSound(
    repository: TutorRepository,
    sessionId: String,
    turnId: Int,
    sentAtMillis: Long,
) {
    val waited = (monotonicMillis() - sentAtMillis).coerceAtLeast(0)
    launch { repository.reportFirstSound(sessionId, turnId, waited) }
}
