package io.github.jithinspace.englishtutor.audio

import javax.inject.Inject

/**
 * Makes Lily's voice ready for the Summary while the "Preparing" page is still showing, so the page appears and she
 * starts reading at the same moment (Jithin: the page was stuck before the first sentence).
 */
interface SummaryVoice {
    /** Returns when the first line is loaded, the voice is off, or the wait is over; never throws. */
    suspend fun ready(texts: List<String>)
}

/** No voice to wait for (tests, and a page that is shown at once). */
object NoSummaryVoice : SummaryVoice {
    override suspend fun ready(texts: List<String>) = Unit
}

/** The real one: all lines are asked for at once, and at most [READY_WAIT_MILLIS] is waited for the first. */
class PageSummaryVoice
    @Inject
    constructor(
        private val voice: PageVoice,
    ) : SummaryVoice {
        override suspend fun ready(texts: List<String>) = voice.makeReady(texts, READY_WAIT_MILLIS)

        private companion object {
            /** A voice later than this after the text is ready is not waited for: the page shows, she starts later. */
            const val READY_WAIT_MILLIS = 4_000L
        }
    }
