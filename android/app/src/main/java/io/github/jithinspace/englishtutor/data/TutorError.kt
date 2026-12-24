package io.github.jithinspace.englishtutor.data

/** Why a call to the tutor server failed, in terms the UI can explain to the learner. */
sealed interface TutorError {
    /** The talk ran 3 times past its length: the server stops taking turns but still gives the summary. */
    data object SessionTooLong : TutorError

    /** "5 more minutes" was refused: not yet time, already used, or the session has no time limit. */
    data object ExtendRefused : TutorError

    /** The server URL or token has not been set yet. */
    data object NotConfigured : TutorError

    /** HTTP 401: the token is wrong. */
    data object Unauthorized : TutorError

    /** HTTP 403 `consent_required`: the learner has not agreed to the data notice (#114). */
    data object ConsentRequired : TutorError

    data object Timeout : TutorError

    /** HTTP 409 `owner_cannot_be_erased`: the owner account cannot be erased from the app. */
    data object OwnerAccount : TutorError

    /** No connection, DNS failure, TLS error and similar. */
    data object Network : TutorError

    /** HTTP 404 or 409: the session is unknown or has already ended. */
    data object SessionGone : TutorError

    /** HTTP 413. */
    data object RecordingTooLong : TutorError

    /** HTTP 415. */
    data object InvalidAudio : TutorError

    /** HTTP 422: the server heard no speech. */
    data class NoSpeech(
        val detail: String?,
    ) : TutorError

    /** Code audio_unreadable (422): the recording arrived damaged or cut off. It must be recorded again. */
    data object AudioUnreadable : TutorError

    /** Code stt_failed (503): the server could not turn the speech into text. */
    data object SpeechRecognitionFailed : TutorError

    /** Code tutor_timeout (503): the tutor took too long. */
    data object TutorTimeout : TutorError

    /** Code tutor_unreachable (503): the server could not reach the tutor service. */
    data object TutorUnreachable : TutorError

    /** Code tutor_busy (503): the tutor service is rate limited or overloaded; try again in a minute. */
    data object TutorBusy : TutorError

    /** Code server_misconfigured (503): the server's own tutor key is wrong. Retrying cannot help. */
    data object ServerMisconfigured : TutorError

    /** Code tutor_refused (502): the tutor declined to answer this turn. */
    data object TutorDeclined : TutorError

    /** HTTP 503 without a more specific code: speech-to-text or the tutor is down; the same request can be resent. */
    data class Unavailable(
        val detail: String?,
    ) : TutorError

    /** Any other server error, or a response the app could not read. */
    data class Server(
        val code: Int,
        val detail: String?,
    ) : TutorError
}

/** Whether sending the same request again can succeed. */
val TutorError.isRetryable: Boolean
    get() =
        when (this) {
            TutorError.Timeout,
            TutorError.Network,
            TutorError.SpeechRecognitionFailed,
            TutorError.TutorTimeout,
            TutorError.TutorUnreachable,
            TutorError.TutorDeclined,
            TutorError.TutorBusy,
            is TutorError.Unavailable,
            is TutorError.Server,
            -> true
            TutorError.Unauthorized -> true // after the learner fixes the token in settings
            TutorError.ConsentRequired -> true // after the learner agrees on the consent page
            TutorError.NotConfigured,
            TutorError.SessionGone,
            TutorError.SessionTooLong,
            TutorError.ExtendRefused,
            TutorError.OwnerAccount,
            TutorError.RecordingTooLong,
            TutorError.InvalidAudio,
            TutorError.AudioUnreadable,
            TutorError.ServerMisconfigured,
            is TutorError.NoSpeech,
            -> false
        }

sealed interface Outcome<out T> {
    data class Success<T>(
        val value: T,
    ) : Outcome<T>

    data class Failure(
        val error: TutorError,
    ) : Outcome<Nothing>
}
