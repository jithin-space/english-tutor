"""Speech-to-text with faster-whisper."""

import asyncio
from pathlib import Path
from typing import Any, Protocol


class UnreadableAudio(ValueError):
    """The recording could not be decoded (damaged or cut off), so retrying it will not help."""


class Transcriber(Protocol):
    async def transcribe(self, wav_path: Path) -> str: ...


class FasterWhisperTranscriber:
    """Loads the Whisper model once, on first use, and runs it off the event loop."""

    def __init__(self, model: str, device: str, compute_type: str) -> None:
        self._args = (model, device, compute_type)
        self._model: Any = None

    def _load(self) -> Any:
        if self._model is None:
            from faster_whisper import WhisperModel  # imported lazily: heavy dependency

            model, device, compute_type = self._args
            self._model = WhisperModel(model, device=device, compute_type=compute_type)
        return self._model

    def _run(self, wav_path: Path) -> str:
        # No VAD filter and no initial prompt: we want what was really said,
        # including fillers and restarts, not a cleaned-up guess.
        from av.error import FFmpegError  # PyAV is installed with faster-whisper
        from faster_whisper.audio import decode_audio

        # Decode first, so a damaged file is told apart from a model failure.
        try:
            samples = decode_audio(str(wav_path), sampling_rate=16000)
        except (EOFError, FFmpegError) as exc:
            raise UnreadableAudio("The recording could not be decoded") from exc
        segments, _info = self._load().transcribe(
            samples, language="en", beam_size=5, condition_on_previous_text=False
        )
        return " ".join(segment.text.strip() for segment in segments).strip()

    async def transcribe(self, wav_path: Path) -> str:
        return await asyncio.to_thread(self._run, wav_path)
