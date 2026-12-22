package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.CorrectionDto
import io.github.jithinspace.englishtutor.data.api.StreamLineDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody
import java.io.IOException
import java.util.Base64

/** Reads the NDJSON answer of `POST /sessions/{id}/turns/stream` (ADR 0005, phase 1). */
internal class TurnStream(
    private val json: Json,
) {
    /** True when the server answered with a stream; a proxy or an old server may send plain JSON instead. */
    fun isStream(body: ResponseBody): Boolean = body.contentType()?.subtype == "x-ndjson"

    /**
     * Reads the `turn` line, which the server sends before any audio, and returns the turn with its audio as a
     * flow that reads the rest of [body] when collected. [body] is closed by that flow, or here on a failure.
     */
    suspend fun open(body: ResponseBody): TurnResult {
        var opened = false
        try {
            val result = readTurn(body)
            opened = true
            return result
        } finally {
            if (!opened) body.close()
        }
    }

    private suspend fun readTurn(body: ResponseBody): TurnResult {
        val first = withContext(Dispatchers.IO) { body.source().readUtf8Line() }
        val line = first?.let { json.decodeFromString<StreamLineDto>(it) }
        if (line == null || line.type != TURN) throw IOException("The stream did not start with a turn line")
        return TurnResult(
            transcript = line.transcript,
            reply = line.reply,
            corrections = line.corrections.map(CorrectionDto::toModel),
            audio = null,
            turnId = line.turnId,
            chunks = audio(body),
            release = { body.close() },
        )
    }

    /**
     * The `audio` lines in order. A repeated or lower index is skipped, `done` and `audio_error` end the flow, and a
     * dropped connection or a line that cannot be read ends it too: the learner keeps the text and what was heard.
     */
    private fun audio(body: ResponseBody): Flow<ReplyAudio> =
        flow {
            body.use {
                var last = -1
                var line = nextLine(body)
                while (line != null && line.type !in END_TYPES) {
                    if (line.type == AUDIO && line.index > last) {
                        val audio = decode(line) ?: return@use
                        last = line.index
                        emit(audio)
                    }
                    line = nextLine(body)
                }
            }
        }.flowOn(Dispatchers.IO)

    private fun nextLine(body: ResponseBody): StreamLineDto? {
        while (true) {
            val text =
                try {
                    body.source().readUtf8Line()
                } catch (_: IOException) {
                    null
                } ?: return null
            if (text.isBlank()) continue
            return try {
                json.decodeFromString<StreamLineDto>(text)
            } catch (_: SerializationException) {
                null
            }
        }
    }

    private fun decode(line: StreamLineDto): ReplyAudio? {
        val format = line.format ?: return null
        val base64 = line.audioBase64 ?: return null
        return try {
            ReplyAudio(Base64.getDecoder().decode(base64), format)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val TURN = "turn"
        const val AUDIO = "audio"
        val END_TYPES = setOf("done", "audio_error", "error")
    }
}
