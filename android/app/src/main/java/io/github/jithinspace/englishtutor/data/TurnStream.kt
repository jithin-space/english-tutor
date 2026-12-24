package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.CorrectionDto
import io.github.jithinspace.englishtutor.data.api.StreamLineDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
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
    private val scope: CoroutineScope,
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
            TURN -> turnOf(line).copy(chunks = audio(body), release = { body.close() })
            AUDIO -> early(body, line)
            HEARD -> early(body, null, heard = line.transcript)
            else -> throw IOException("The stream did not start with a turn, heard or audio line")
        }
    }

    /**
     * An early stream (ADR 0005, phase 2): the sound comes first and the text after it. The server saves the turn only
     * if the connection stays open until the `turn` line, so a reader of its own keeps reading when the sound is
     * stopped (Replay, a new session): it queues the sentences, completes `textLater` and closes the body itself.
     */
    private fun early(
        body: ResponseBody,
        firstLine: StreamLineDto?,
        heard: String? = null,
    ): TurnResult {
        val sentences = Channel<ReplyAudio>(Channel.UNLIMITED)
        val later = CompletableDeferred<Outcome<TurnResult>>()
        scope.launch {
            try {
                body.use { readEarly(body, firstLine, sentences, later) }
            } finally {
                sentences.close()
                later.complete(Outcome.Failure(TutorError.Network))
            }
        }
        return TurnResult(
            transcript = "",
            reply = "",
            corrections = emptyList(),
            audio = null,
            chunks = sentences.receiveAsFlow(),
            textLater = later,
            heard = heard,
        )
    }

    private fun readEarly(
        body: ResponseBody,
        firstLine: StreamLineDto?,
        sentences: Channel<ReplyAudio>,
        later: CompletableDeferred<Outcome<TurnResult>>,
    ) {
        val spoken = Spoken()
        // After a `heard` line there is no first line yet: the sound may be a while away.
        var line: StreamLineDto? = firstLine ?: nextLine(body)
        while (line != null && line.type != DONE) {
            when (line.type) {
                AUDIO -> offer(line, spoken, sentences)
                AUDIO_ERROR -> spoken.speaking = false
                TURN -> later.complete(Outcome.Success(turnOf(line)))
                ERROR -> {
                    later.complete(Outcome.Failure(errorFor(line.code)))
                    return
                }
            }
            line = nextLine(body)
        }
    }

    /** Queues one sentence unless the sound already ended or the index is a repeat; reading goes on for the turn. */
    private fun offer(
        line: StreamLineDto,
        spoken: Spoken,
        sentences: Channel<ReplyAudio>,
    ) {
        if (!spoken.speaking || line.index <= spoken.last) return
        val audio = decode(line)
        if (audio == null) {
            spoken.speaking = false
        } else {
            spoken.last = line.index
            sentences.trySend(audio)
        }
    }

    private class Spoken {
        var last = -1
        var speaking = true
    }

    private fun turnOf(line: StreamLineDto) =
        TurnResult(
            transcript = line.transcript,
            reply = line.reply,
            corrections = line.corrections.map(CorrectionDto::toModel),
            audio = null,
            turnId = line.turnId,
            endSession = line.endSession,
            action = LilyAction.parse(line.action),
            topic = line.topic,
            wordsSaid = line.wordsSaid,
        )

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
            ReplyAudio(
                Base64.getDecoder().decode(base64),
                format,
                line.text,
                line.ack,
                line.words.map { WordTime(it.word, it.startMs, it.endMs) },
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val TURN = "turn"
        const val HEARD = "heard"
        const val AUDIO = "audio"
        const val ERROR = "error"
        const val DONE = "done"
        const val AUDIO_ERROR = "audio_error"
        val END_TYPES = setOf(DONE, AUDIO_ERROR, ERROR)
    }
}
