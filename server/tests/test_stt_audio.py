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


@pytest.mark.parametrize(
    ("container", "codec", "rate", "extension"),
    [("ogg", "libopus", 48000, "ogg"), ("mp4", "aac", 16000, "m4a")],
)
def test_decode_audio_reads_compressed_uploads(
    tmp_path: Path, container: str, codec: str, rate: int, extension: str
) -> None:
    """The formats the server accepts instead of WAV decode, and our sniffing names them."""
    av = pytest.importorskip("av")
    numpy = pytest.importorskip("numpy")
    from app.turns import audio_extension

    path = tmp_path / f"turn.{extension}"
    output = av.open(str(path), "w", format=container)
    stream = output.add_stream(codec, rate=rate)
    resampler = av.AudioResampler(
        format="s16" if codec == "libopus" else "fltp", layout="mono", rate=rate
    )
    frame = av.AudioFrame.from_ndarray(
        numpy.zeros((1, 16000), dtype="int16"), format="s16", layout="mono"
    )
    frame.sample_rate = 16000
    for resampled in resampler.resample(frame):
        for packet in stream.encode(resampled):
            output.mux(packet)
    for packet in stream.encode(None):
        output.mux(packet)
    output.close()

    assert audio_extension(path.read_bytes()) == extension
    samples = audio.decode_audio(str(path))
    # AAC pads its last frame, so allow a little over one second.
    assert 15000 <= samples.shape[0] <= 18000


@pytest.mark.parametrize("data", [b"OggS" + bytes(40), b"\x00\x00\x00\x1cftypisom" + bytes(40)])
def test_a_damaged_recording_raises_unreadable_audio(tmp_path: Path, data: bytes) -> None:
    """The real decoder, not a fake: a cut-off upload must not look like a server failure."""
    pytest.importorskip("av")
    import asyncio

    from app.stt import FasterWhisperTranscriber, UnreadableAudio

    path = tmp_path / "bad.bin"
    path.write_bytes(data)
    with pytest.raises(UnreadableAudio):
        asyncio.run(FasterWhisperTranscriber("tiny", "cpu", "int8").transcribe(path))
