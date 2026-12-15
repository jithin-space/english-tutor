"""Streams a turn's reply to the app one spoken sentence at a time (ADR 0005).

Everything that can fail with an HTTP status (token, session, upload, speech-to-text, the
tutor, saving the turn) has already happened in the route by the time a stream starts.
This module only turns the saved turn into NDJSON lines and speaks each sentence.
"""

import base64
import json
import logging
import time
from collections.abc import AsyncIterator
from typing import Any

from .metrics import TurnRecorder, ms_since
from .store import Store
from .tts import Speaker
from .turns import TurnResult

log = logging.getLogger("english_tutor")

# Words that end in a full stop without ending the sentence.
_ABBREVIATIONS = {"mr.", "mrs.", "ms.", "dr.", "prof.", "st.", "vs.", "etc.", "e.g.", "i.e."}
_CLOSERS = "\"')]”’"


def split_sentences(text: str) -> list[str]:
    """Splits spoken text into sentences, keeping abbreviations, decimals and "..." together."""
    sentences: list[str] = []
    current: list[str] = []
    words = text.split()
    for number, word in enumerate(words):
        current.append(word)
        core = word.rstrip(_CLOSERS)
        last = number == len(words) - 1
        ends = core.endswith(("!", "?")) or (
            core.endswith(".") and core.lower() not in _ABBREVIATIONS
        )
        # "Well..." continues; "Wait... What?" is two sentences only if more follows a real end.
        if ends and (last or not core.endswith(("...", "…"))):
            sentences.append(" ".join(current))
            current = []
    if current:
        sentences.append(" ".join(current))
    return sentences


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
        }
    )
    first_audio_ms: float | None = None
    try:
        for index, sentence in enumerate(split_sentences(result.reply)):
            audio = await speaker.speak(sentence)
            if first_audio_ms is None:
                first_audio_ms = (time.monotonic() - started) * 1000
            yield ndjson(
                {
                    "type": "audio",
                    "index": index,
                    "format": speaker.audio_format,
                    "audio_base64": base64.b64encode(audio).decode(),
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
