"""Text-to-speech through Kokoro-FastAPI: speech, and speech with the time of every word."""

import base64
import logging
import re
from dataclasses import dataclass
from typing import Any, Protocol

import httpx

log = logging.getLogger("english_tutor")


@dataclass(frozen=True)
class WordTime:
    """One word of a spoken sentence and when it is said, in milliseconds from the start of
    that sentence's audio. Punctuation is part of the word it follows ("Hello,")."""

    word: str
    start_ms: int
    end_ms: int

    def as_json(self) -> dict[str, Any]:
        return {"word": self.word, "start_ms": self.start_ms, "end_ms": self.end_ms}


@dataclass(frozen=True)
class Spoken:
    audio: bytes
    words: list[WordTime] | None = None  # None: no times (the app highlights the sentence)


class Speaker(Protocol):
    audio_format: str

    async def speak(self, text: str) -> bytes: ...

    async def speak_timed(self, text: str) -> Spoken:
        """Like `speak`, with the word times when the voice can give them. Never fails
        because of the times: without them the audio comes alone."""
        ...


_PUNCTUATION_ONLY = re.compile(r"^[^\w]+$", re.UNICODE)


def words_from_timestamps(text: str, stamps: list[dict[str, Any]]) -> list[WordTime] | None:
    """Kokoro's timestamps as one WordTime per word of `text` (split on spaces). Punctuation
    entries join the word before them. None when the words do not line up with the text:
    a wrong highlight is worse than none."""
    merged: list[WordTime] = []
    for stamp in stamps:
        word = str(stamp.get("word", ""))
        start = int(round(float(stamp["start_time"]) * 1000))
        end = int(round(float(stamp["end_time"]) * 1000))
        if _PUNCTUATION_ONLY.match(word) and merged:
            last = merged[-1]
            merged[-1] = WordTime(last.word + word, last.start_ms, max(last.end_ms, end))
        else:
            merged.append(WordTime(word, start, max(start, end)))
    if len(merged) != len(text.split()):
        return None
    return merged


class KokoroSpeaker:
    audio_format = "mp3"

    def __init__(self, base_url: str, voice: str, speed: float) -> None:
        self._client = httpx.AsyncClient(base_url=base_url, timeout=60)
        self._voice = voice
        self._speed = speed
        self._timed_route = True  # off for good if this Kokoro has no such route

    def _payload(self, text: str) -> dict[str, Any]:
        return {
            "model": "kokoro",
            "input": text,
            "voice": self._voice,
            "speed": self._speed,
            "response_format": self.audio_format,
        }

    async def speak(self, text: str) -> bytes:
        response = await self._client.post("/v1/audio/speech", json=self._payload(text))
        response.raise_for_status()
        return response.content

    async def speak_timed(self, text: str) -> Spoken:
        if self._timed_route:
            try:
                response = await self._client.post(
                    "/dev/captioned_speech", json={**self._payload(text), "stream": False}
                )
                if response.status_code in (404, 405, 422):
                    self._timed_route = False
                    log.warning("Kokoro has no usable captioned_speech route; no word times")
                else:
                    response.raise_for_status()
                    body = response.json()
                    audio = base64.b64decode(body["audio"])
                    return Spoken(audio, words_from_timestamps(text, body["timestamps"]))
            except Exception as exc:  # speech must never fail because of the times
                log.warning("Word times failed, using plain speech: %s", type(exc).__name__)
        return Spoken(await self.speak(text))

    async def aclose(self) -> None:
        await self._client.aclose()
