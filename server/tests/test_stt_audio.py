"""Checks that faster-whisper can decode the WAV files the app uploads."""

import wave
from pathlib import Path

import pytest

audio = pytest.importorskip("faster_whisper.audio")


def test_decode_audio_reads_a_wav_file(tmp_path: Path) -> None:
    wav_path = tmp_path / "turn.wav"
    with wave.open(str(wav_path), "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(16000)
        wav.writeframes(b"\0\0" * 16000)  # one second of silence

    samples = audio.decode_audio(str(wav_path))

    assert samples.shape == (16000,)
