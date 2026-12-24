package io.github.jithinspace.englishtutor.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import retrofit2.HttpException

/** Turns a failed HTTP call into the [TutorError] the screens explain: by the server's `code` first, then by status. */
internal class HttpErrors(
    private val json: Json,
) {
    fun of(e: HttpException): TutorError {
        val body = e.response()?.errorBody()?.string()
        val detail = body?.let { parseField(it, "detail") }
        val code = body?.let { parseField(it, "code") }
        coded(code)?.let { return it }
        return when (e.code()) {
            HTTP_UNAUTHORIZED -> TutorError.Unauthorized
            HTTP_NOT_FOUND, HTTP_CONFLICT -> TutorError.SessionGone
            HTTP_TOO_LARGE -> TutorError.RecordingTooLong
            HTTP_UNSUPPORTED_MEDIA -> TutorError.InvalidAudio
            HTTP_UNPROCESSABLE -> TutorError.NoSpeech(detail)
            HTTP_UNAVAILABLE -> TutorError.Unavailable(detail)
            else -> TutorError.Server(e.code(), detail)
        }
    }

    /** The server's stable `code` for a failed stage (see server/README.md, "Error codes"). */
    fun coded(code: String?): TutorError? =
        when (code) {
            "audio_unreadable" -> TutorError.AudioUnreadable
            "stt_failed" -> TutorError.SpeechRecognitionFailed
            "tutor_timeout" -> TutorError.TutorTimeout
            "tutor_unreachable" -> TutorError.TutorUnreachable
            "tutor_refused" -> TutorError.TutorDeclined
            "tutor_busy" -> TutorError.TutorBusy
            "server_misconfigured" -> TutorError.ServerMisconfigured
            "consent_required" -> TutorError.ConsentRequired
            "owner_cannot_be_erased" -> TutorError.OwnerAccount
            "session_too_long" -> TutorError.SessionTooLong
            "not_time_yet", "already_extended", "no_time_limit" -> TutorError.ExtendRefused
            else -> null
        }

    /** FastAPI errors look like {"detail": "...", "code": "..."}; validation errors have a list in detail. */
    private fun parseField(
        body: String,
        field: String,
    ): String? =
        try {
            (json.parseToJsonElement(body).jsonObject[field] as? JsonPrimitive)
                ?.takeIf { it.isString }
                ?.content
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    companion object {
        const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_TOO_LARGE = 413
        private const val HTTP_UNSUPPORTED_MEDIA = 415
        private const val HTTP_UNPROCESSABLE = 422
        private const val HTTP_UNAVAILABLE = 503
    }
}
