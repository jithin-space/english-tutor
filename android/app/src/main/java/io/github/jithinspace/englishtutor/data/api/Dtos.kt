package io.github.jithinspace.englishtutor.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SessionDto(
    @SerialName("session_id") val sessionId: String,
    val greeting: String,
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
)

@Serializable
data class CorrectionDto(
    val original: String,
    val corrected: String,
    val explanation: String,
    val pattern: String,
)

@Serializable
data class TurnDto(
    @SerialName("turn_id") val turnId: Int,
    val transcript: String,
    val reply: String,
    val corrections: List<CorrectionDto> = emptyList(),
    @SerialName("audio_format") val audioFormat: String? = null,
    @SerialName("audio_base64") val audioBase64: String? = null,
)

@Serializable
data class ErrorPatternDto(
    val pattern: String,
    val example: String,
    val fix: String,
)

@Serializable
data class SessionEndDto(
    @SerialName("session_id") val sessionId: String,
    val summary: String,
    val strengths: List<String> = emptyList(),
    val errors: List<ErrorPatternDto> = emptyList(),
    @SerialName("focus_next") val focusNext: List<String> = emptyList(),
)
