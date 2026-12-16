"""Speech-to-text with faster-whisper."""

import asyncio
import threading
from pathlib import Path
from typing import Any, Protocol


class UnreadableAudio(ValueError):
    """The recording could not be decoded (damaged or cut off), so retrying it will not help."""


class Transcriber(Protocol):
    async def transcribe(self, wav_path: Path) -> str: ...


class FasterWhisperTranscriber:
    """Loads the Whisper model once, on first use, and runs it off the event loop."""

    def __init__(self, model: str, device: str, compute_type: str, beam_size: int = 5) -> None:
        self._args = (model, device, compute_type)
        self._beam_size = beam_size
        self._model: Any = None
        # The warm-up thread and a first turn can load at the same time: build the model once.
        self._load_lock = threading.Lock()

    def _load(self) -> Any:
        with self._load_lock:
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
            samples,
            language="en",
            beam_size=self._beam_size,
            condition_on_previous_text=False,
        )
        return " ".join(segment.text.strip() for segment in segments).strip()

    async def transcribe(self, wav_path: Path) -> str:
        return await asyncio.to_thread(self._run, wav_path)

    def _warm(self) -> None:
        import numpy as np

        model = self._load()
        # One second of silence runs the whole path once, so the first real turn is not the
        # one that pays for loading the model and for the first-call set-up.
        segments, _info = model.transcribe(
            np.zeros(16000, dtype=np.float32),
            language="en",
            beam_size=self._beam_size,
            condition_on_previous_text=False,
        )
        for _ in segments:  # the generator does the work only when it is read
            pass

    async def warm_up(self) -> None:
        await asyncio.to_thread(self._warm)
