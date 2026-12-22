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
    soundAtMillis: Long = monotonicMillis(),
) {
    val waited = (soundAtMillis - sentAtMillis).coerceAtLeast(0)
    launch { repository.reportFirstSound(sessionId, turnId, waited) }
}

/**
 * In an early reply (ADR 0005, phase 2) the sound can start before the turn is known, so the report waits for both:
 * the moment the first sound started, and the turn's id from the `turn` line.
 */
internal class EarlyFirstSound(
    private val scope: CoroutineScope,
    private val repository: TutorRepository,
    private val sessionId: String,
    private val sentAtMillis: Long,
) {
    private var soundAtMillis: Long? = null
    private var turnId: Int? = null
    private var reported = false

    fun soundStarted() {
        if (soundAtMillis == null) soundAtMillis = monotonicMillis()
        reportWhenKnown()
    }

    fun turnKnown(id: Int) {
        turnId = id
        reportWhenKnown()
    }

    private fun reportWhenKnown() {
        val sound = soundAtMillis
        val id = turnId
        if (reported || sound == null || id == null) return
        reported = true
        scope.reportFirstSound(repository, sessionId, id, sentAtMillis, sound)
    }
}
