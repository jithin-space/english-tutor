package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.CorrectionDto
import io.github.jithinspace.englishtutor.data.api.StreamLineDto
import kotlinx.coroutines.CompletableDeferred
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

/**
 * Reads the NDJSON answer of `POST /sessions/{id}/turns/stream` (ADR 0005). Phase 1 sends the `turn` line first, then
 * the `audio` lines. With `early=true` (phase 2) the `audio` lines come first and the `turn` line after them, or an
 * `error` line when the tutor failed after the first sentence ([errorFor] maps its code).
 */
internal class TurnStream(
    private val json: Json,
    private val errorFor: (String?) -> TutorError,
) {
    /** True when the server answered with a stream; a proxy or an old server may send plain JSON instead. */
    fun isStream(body: ResponseBody): Boolean = body.contentType()?.subtype == "x-ndjson"

    /**
     * Reads the first line and returns the turn with its audio as a flow that reads the rest of [body] when
     * collected. [body] is closed by that flow, by `release`, or here on a failure.
     */
    suspend fun open(body: ResponseBody): TurnResult {
        var opened = false
        try {
            val result = readFirst(body)
            opened = true
            return result
        } finally {
            if (!opened) body.close()
        }
    }

    private suspend fun readFirst(body: ResponseBody): TurnResult {
        val first = withContext(Dispatchers.IO) { body.source().readUtf8Line() }
        val line = first?.let { json.decodeFromString<StreamLineDto>(it) }
        return when (line?.type) {
            TURN -> turnOf(line).copy(chunks = audio(body, null, null), release = { body.close() })
            AUDIO -> {
                val later = CompletableDeferred<Outcome<TurnResult>>()
                TurnResult(
                    transcript = "",
                    reply = "",
                    corrections = emptyList(),
                    audio = null,
                    chunks = audio(body, line, later),
                    release = {
                        body.close()
                        later.complete(Outcome.Failure(TutorError.Network))
                    },
                    textLater = later,
                )
            }
            else -> throw IOException("The stream did not start with a turn or an audio line")
        }
    }

    private fun turnOf(line: StreamLineDto) =
        TurnResult(
            transcript = line.transcript,
            reply = line.reply,
            corrections = line.corrections.map(CorrectionDto::toModel),
            audio = null,
            turnId = line.turnId,
        )

    /**
     * The `audio` lines in order, starting with [firstLine] when it was already read. A repeated or lower index is
     * skipped, `done` and `audio_error` end the flow, and a dropped connection or a line that cannot be read ends it
     * too: the learner keeps the text and what was heard. In an early stream the `turn` or `error` line completes
     * [later]; a stream that ends without either fails it as a network problem.
     */
    private fun audio(
        body: ResponseBody,
        firstLine: StreamLineDto?,
        later: CompletableDeferred<Outcome<TurnResult>>?,
    ): Flow<ReplyAudio> =
        flow {
            try {
                body.use {
                    var last = -1
                    var line = firstLine ?: nextLine(body)
                    while (line != null && line.type !in END_TYPES) {
                        if (line.type == AUDIO && line.index > last) {
                            val audio = decode(line) ?: return@use
                            last = line.index
                            emit(audio)
                        } else if (line.type == TURN) {
                            later?.complete(Outcome.Success(turnOf(line)))
                        }
                        line = nextLine(body)
                    }
                    if (line?.type == ERROR) later?.complete(Outcome.Failure(errorFor(line.code)))
                }
            } finally {
                later?.complete(Outcome.Failure(TutorError.Network))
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
        const val ERROR = "error"
        val END_TYPES = setOf("done", "audio_error", ERROR)
    }
}
