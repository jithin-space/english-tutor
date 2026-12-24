"""Streams a turn's reply to the app one spoken sentence at a time (ADR 0005).

Everything that can fail with an HTTP status (token, session, upload, speech-to-text, the
tutor, saving the turn) has already happened in the route by the time a stream starts.
This module only turns the saved turn into NDJSON lines and speaks each sentence.
"""

import asyncio
import base64
import json
import logging
import time
from collections.abc import AsyncIterator
from dataclasses import dataclass, field
from typing import Any

from .metrics import TurnRecorder, ms_since
from .replystream import ReplyEnd
from .schemas import TutorTurn
from .store import Store
from .tts import Speaker, WordTime
from .turns import TurnResult
from .tutor import TutorRefused, TutorUnavailable

log = logging.getLogger("english_tutor")

# Words that end in a full stop without ending the sentence.
_ABBREVIATIONS = {"mr.", "mrs.", "ms.", "dr.", "prof.", "st.", "vs.", "etc.", "e.g.", "i.e."}
_CLOSERS = "\"')]”’"


def _ends_sentence(word: str) -> bool:
    core = word.rstrip(_CLOSERS)
    return core.endswith(("!", "?")) or (core.endswith(".") and core.lower() not in _ABBREVIATIONS)


def split_sentences(text: str) -> list[str]:
    """Splits spoken text into sentences, keeping abbreviations, decimals and "..." together."""
    sentences: list[str] = []
    current: list[str] = []
    words = text.split()
    for number, word in enumerate(words):
        current.append(word)
        last = number == len(words) - 1
        ends = _ends_sentence(word)
        core = word.rstrip(_CLOSERS)
        # "Well..." continues; "Wait... What?" is two sentences only if more follows a real end.
        if ends and (last or not core.endswith(("...", "…"))):
            sentences.append(" ".join(current))
            current = []
    if current:
        sentences.append(" ".join(current))
    return sentences


def _ms_or_none(value: float | None) -> str:
    return "none" if value is None else f"{value:.0f}"


def words_field(words: "list[WordTime] | None") -> dict[str, Any]:
    """The optional `words` of an audio line: when each word is said, in ms from the start of
    this sentence's audio. Absent when the voice gave no times (old apps ignore it either way)."""
    return {"words": [w.as_json() for w in words]} if words else {}


def ndjson(event: dict[str, Any]) -> bytes:
    return (json.dumps(event, ensure_ascii=False) + "\n").encode()


async def stream_turn(
    result: TurnResult,
    speaker: Speaker,
    *,
    session_id: str,
    started: float,
    stt_ms: float,
    tutor_ms: float,
    recorder: TurnRecorder | None = None,
    store: Store | None = None,
) -> AsyncIterator[bytes]:
    """The text and corrections first, then one audio line per sentence, then `done`.

    A text-to-speech failure ends the stream with `audio_error`: the text is already
    with the app. If the app disconnects, the task is cancelled at the next await and
    no further sentence is sent to Kokoro.
    """
    yield ndjson(
        {
            "type": "turn",
            "turn_id": result.turn_id,
            "transcript": result.transcript,
            "reply": result.reply,
            "corrections": [c.model_dump() for c in result.corrections],
            "end_session": result.end_session,
            "action": result.action,
            "topic": result.topic,
            "words_said": result.words_said,
        }
    )
    first_audio_ms: float | None = None
    try:
        for index, sentence in enumerate(split_sentences(result.reply)):
            spoken = await speaker.speak_timed(sentence)
            if first_audio_ms is None:
                first_audio_ms = (time.monotonic() - started) * 1000
            yield ndjson(
                {
                    "type": "audio",
                    "index": index,
                    "format": speaker.audio_format,
                    "audio_base64": base64.b64encode(spoken.audio).decode(),
                    **words_field(spoken.words),
                }
            )
    except Exception:  # a cancelled stream raises CancelledError, which passes through
        log.exception("Text-to-speech failed while streaming")
        if recorder:
            recorder.fail(None, "tts", name="tts_failed")
        yield ndjson({"type": "audio_error"})
        return
    finally:
        if recorder and store:
            # Also runs when the app disconnects: a cut-off turn still tells us how far it got.
            now = time.monotonic()
            recorder.first_audio_ms = None if first_audio_ms is None else round(first_audio_ms)
            recorder.tts_ms = round((now - started) * 1000 - stt_ms - tutor_ms)
            recorder.total_ms = ms_since(started, now)
            recorder.save(store)
        # Where the turn's time went. No learner text. first_audio_ms is a server measure:
        # the phone adds network and decoding time.
        log.info(
            "turn_timing session=%s stt_ms=%d tutor_ms=%d first_audio_ms=%s total_ms=%d",
            session_id,
            stt_ms,
            tutor_ms,
            "none" if first_audio_ms is None else f"{first_audio_ms:.0f}",
            (time.monotonic() - started) * 1000,
        )
    yield ndjson({"type": "done"})


# ---- Phase 2: speak while Claude is still writing (ADR 0005) ----


@dataclass(frozen=True)
class Sentence:
    """One finished sentence of the reply, ready to be spoken."""

    text: str
    # When it was finished (time.monotonic), only to time the turn: not part of its identity.
    ready_at: float = field(default_factory=time.monotonic, compare=False)


def error_code(error: BaseException) -> str:
    """The code the app sees in the `error` line: the tutor's own codes, `tutor_refused`, or
    `internal_error` for anything else (for example a database error while saving)."""
    if isinstance(error, TutorRefused):
        return "tutor_refused"
    if isinstance(error, TutorUnavailable):
        return error.code
    return "internal_error"


@dataclass(frozen=True)
class TurnFailed:
    """The tutor or saving failed after the stream had started."""

    error: BaseException


async def early_events(
    pieces: AsyncIterator[str | ReplyEnd | TutorTurn],
) -> AsyncIterator[Sentence | TutorTurn]:
    """Turns the reply's text, as it is written, into finished sentences, then the turn.

    A sentence is finished when a space follows its closing mark, or when the reply ends.
    The validated reply has the last word: anything it has beyond what was already sent
    is sent too, so the learner never hears less than the saved reply says.
    """
    text = ""
    sent = 0
    ended = False
    async for item in pieces:
        if isinstance(item, TutorTurn):
            for sentence in split_sentences(item.reply)[sent:]:
                yield Sentence(sentence)
            yield item
            return
        if isinstance(item, ReplyEnd):
            ended = True
        else:
            text += item
        parts = split_sentences(text)
        # The last part is finished once a space follows its closing mark, or the reply ends.
        last_done = ended or (
            text[-1:].isspace()
            and bool(parts)
            and _ends_sentence(parts[-1].split()[-1])
            and not parts[-1].rstrip(_CLOSERS).endswith(("...", "…"))
        )
        finished = parts if last_done else parts[:-1]
        for sentence in finished[sent:]:
            yield Sentence(sentence)
        sent = max(sent, len(finished))


def _turn_line(result: TurnResult) -> bytes:
    return ndjson(
        {
            "type": "turn",
            "turn_id": result.turn_id,
            "transcript": result.transcript,
            "reply": result.reply,
            "corrections": [c.model_dump() for c in result.corrections],
            "end_session": result.end_session,
            "action": result.action,
            "topic": result.topic,
            "words_said": result.words_said,
        }
    )


async def stream_turn_early(
    first: Sentence | TurnResult | TurnFailed | None,
    queue: "asyncio.Queue[Sentence | TurnResult | TurnFailed | None]",
    producer: "asyncio.Task[None]",
    speaker: Speaker,
    *,
    session_id: str,
    started: float,
    stt_ms: float,
    recorder: TurnRecorder | None = None,
    store: Store | None = None,
    ack: bytes | None = None,
    ack_format: str = "mp3",
    heard: str | None = None,
) -> AsyncIterator[bytes]:
    """Speaks each sentence as the tutor finishes writing it.

    With `ack` (a short clip such as "Mm-hm.") the stream starts with it at once, as `audio`
    index 0 with `"ack": true` and no text, and `first` is None: the stream has not waited for
    the tutor, so a tutor failure before its first sentence comes as an `error` line after the
    clip, not as an HTTP error. The real sentences then start at index 1. `first_audio_ms`
    still means the first real sentence; the clip's time is logged as `ack_ms`.

    With `heard` (only when the app asked with the X-Stream-Heard header) the very first line is
    `{"type": "heard", "transcript": ...}`, sent as soon as speech to text is done, so the app can
    show the learner's words before any reply. Like the clip, it means the stream has not waited
    for the tutor: a tutor failure before its first sentence then comes as an `error` line.

    Lines: `audio` (index, text, audio_base64) for each sentence as soon as it is spoken,
    `turn` (the saved turn with the corrections) when the tutor has finished and the turn is
    saved, then `done`. `audio_error` once if speech fails (the text still arrives in `turn`);
    `error` with a code if the tutor fails after the first sentence. If the app disconnects,
    the tutor call is cancelled and the turn is not saved, so a retry with the same
    Idempotency-Key runs normally.
    """
    first_audio_ms: float | None = None
    ack_ms: float | None = None
    first_ready_ms: float | None = None  # first sentence finished by the tutor
    first_speak_ms: float | None = None  # Kokoro time for that sentence
    first_words = 0
    index = 0
    speaking = True
    failed_code: str | None = None
    item: Sentence | TurnResult | TurnFailed | None = first
    try:
        if heard is not None:
            yield ndjson({"type": "heard", "transcript": heard})
        if ack is not None:
            ack_ms = (time.monotonic() - started) * 1000
            yield ndjson(
                {
                    "type": "audio",
                    "index": index,
                    "ack": True,
                    "format": ack_format,
                    "audio_base64": base64.b64encode(ack).decode(),
                }
            )
            index += 1
        if first is None:  # nothing has been waited for yet: the clip or the heard line went out
            item = await queue.get()
            if item is None:  # the tutor ended without saying anything
                item = TurnFailed(TutorRefused("Claude gave no reply"))
        while item is not None:
            if isinstance(item, Sentence):
                if speaking:
                    try:
                        speak_began = time.monotonic()
                        spoken = await speaker.speak_timed(item.text)
                    except Exception:  # a cancelled stream raises CancelledError: passes through
                        log.exception("Text-to-speech failed while streaming")
                        if recorder:
                            recorder.fail(None, "tts", name="tts_failed")
                        speaking = False
                        yield ndjson({"type": "audio_error"})
                    else:
                        if first_audio_ms is None:
                            now = time.monotonic()
                            first_audio_ms = (now - started) * 1000
                            first_ready_ms = (item.ready_at - started) * 1000
                            first_speak_ms = (now - speak_began) * 1000
                            first_words = len(item.text.split())
                        yield ndjson(
                            {
                                "type": "audio",
                                "index": index,
                                "text": item.text,
                                "format": speaker.audio_format,
                                "audio_base64": base64.b64encode(spoken.audio).decode(),
                                **words_field(spoken.words),
                            }
                        )
                        index += 1
            elif isinstance(item, TurnResult):
                yield _turn_line(item)
            else:
                failed_code = error_code(item.error)
                log.warning(
                    "The turn failed after the stream started: %s",
                    item.error,
                    exc_info=failed_code == "internal_error" and item.error,
                )
                if recorder:
                    recorder.fail(None, "tutor", name=failed_code)
                yield ndjson({"type": "error", "code": failed_code})
                return
            item = await queue.get()
    finally:
        if not producer.done():
            producer.cancel()  # the app left, or the stream ended early: stop paying for Claude
        if recorder and store:
            now = time.monotonic()
            recorder.first_audio_ms = None if first_audio_ms is None else round(first_audio_ms)
            recorder.first_sentence_ms = None if first_ready_ms is None else round(first_ready_ms)
            recorder.first_sentence_tts_ms = (
                None if first_speak_ms is None else round(first_speak_ms)
            )
            recorder.total_ms = ms_since(started, now)
            tutor_ms = recorder.tutor_ms or 0
            recorder.tts_ms = max(0, round((now - started) * 1000 - stt_ms - tutor_ms))
            recorder.save(store)
        log.info(
            "turn_timing session=%s stt_ms=%d first_audio_ms=%s total_ms=%d early=1 "
            "first_sentence_ms=%s first_sentence_tts_ms=%s first_sentence_words=%d ack_ms=%s",
            session_id,
            stt_ms,
            _ms_or_none(first_audio_ms),
            (time.monotonic() - started) * 1000,
            _ms_or_none(first_ready_ms),
            _ms_or_none(first_speak_ms),
            first_words,
            _ms_or_none(ack_ms),
        )
    yield ndjson({"type": "done"})
