package io.github.jithinspace.englishtutor.data

/** Why a call to the tutor server failed, in terms the UI can explain to the learner. */
sealed interface TutorError {
    /** The server URL or token has not been set yet. */
    data object NotConfigured : TutorError

    /** HTTP 401: the token is wrong. */
    data object Unauthorized : TutorError

    data object Timeout : TutorError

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

    /** HTTP 503: speech-to-text or the tutor is down; the same request can be sent again. */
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
            TutorError.Timeout, TutorError.Network, is TutorError.Unavailable, is TutorError.Server -> true
            TutorError.Unauthorized -> true // after the learner fixes the token in settings
            TutorError.NotConfigured,
            TutorError.SessionGone,
            TutorError.RecordingTooLong,
            TutorError.InvalidAudio,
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
