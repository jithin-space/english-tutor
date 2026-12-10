"""Text-to-speech through Kokoro-FastAPI's OpenAI-compatible endpoint."""

from typing import Protocol

import httpx


class Speaker(Protocol):
    audio_format: str

    async def speak(self, text: str) -> bytes: ...


class KokoroSpeaker:
    audio_format = "mp3"

    def __init__(self, base_url: str, voice: str, speed: float) -> None:
        self._client = httpx.AsyncClient(base_url=base_url, timeout=60)
        self._voice = voice
        self._speed = speed

    async def speak(self, text: str) -> bytes:
        response = await self._client.post(
            "/v1/audio/speech",
            json={
                "model": "kokoro",
                "input": text,
                "voice": self._voice,
                "speed": self._speed,
                "response_format": self.audio_format,
            },
        )
        response.raise_for_status()
        return response.content

    async def aclose(self) -> None:
        await self._client.aclose()
