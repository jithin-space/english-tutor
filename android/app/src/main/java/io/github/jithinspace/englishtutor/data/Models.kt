package io.github.jithinspace.englishtutor.data

/** Spoken audio returned by the server, for example an MP3 of the tutor's reply. */
class ReplyAudio(
    val bytes: ByteArray,
    val format: String,
)

data class SessionStart(
    val sessionId: String,
    val greeting: String,
    val audio: ReplyAudio?,
)

data class Correction(
    val original: String,
    val corrected: String,
    val explanation: String,
)

data class TurnResult(
    val transcript: String,
    val reply: String,
    val corrections: List<Correction>,
    val audio: ReplyAudio?,
)

data class ErrorNote(
    val pattern: String,
    val example: String,
    val fix: String,
)

data class SessionSummary(
    val summary: String,
    val strengths: List<String>,
    val errors: List<ErrorNote>,
    val focusNext: List<String>,
)
