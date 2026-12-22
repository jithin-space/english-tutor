"""Times speech-to-text at different beam sizes and checks that the words stay the same.

For issue #28 (time before Lily speaks). `WHISPER_BEAM_SIZE` is 5; a smaller beam is faster,
but it must not change what Whisper hears, because the corrections depend on it. This
speaks learner-like sentences (with the usual slips) through Kokoro, then transcribes each
clip at beam 5, 2 and 1, and prints the time and how many words differ from the beam-5 text.

Run it inside the api container, so it uses the same model, CPU and settings as the server
(the image has no scripts folder, so the file goes in on stdin):

    docker compose exec -T api python - < scripts/stt_bench.py

It prints no secrets and no learner text; the sentences are made up and are in this file.
Limits to keep in mind: Kokoro's clean voice is easier than a real phone recording, so a
beam that looks safe here can still lose words on a noisy or accented clip. Treat the result
as a reason to try a smaller beam on real turns, not as proof. It changes no setting.
"""

import statistics
import tempfile
import time
from pathlib import Path
from typing import Any

import httpx
from faster_whisper import WhisperModel
from faster_whisper.audio import decode_audio

from app.config import get_settings

SENTENCES = [
    "Yesterday I go to office and we discuss about the new project with client.",
    "The client want a mobile app for their delivery team, it should works offline.",
    "We are planning to use Kotlin and a small Python server.",
    "I am working on geospatial data and free software since many years.",
    "Can you help me to prepare for the meeting tomorrow morning?",
    "My manager asked how we can reduce the cost of the servers.",
]
BEAMS = (5, 2, 1)
ROUNDS = 3


def speak(text: str, base_url: str, voice: str) -> bytes:
    response = httpx.post(
        f"{base_url}/v1/audio/speech",
        json={"model": "kokoro", "input": text, "voice": voice, "response_format": "wav"},
        timeout=60,
    )
    response.raise_for_status()
    return response.content


def word_differences(a: str, b: str) -> int:
    """Word-level edit distance between two texts."""
    x, y = a.lower().split(), b.lower().split()
    row = list(range(len(y) + 1))
    for i, wx in enumerate(x, 1):
        new = [i]
        for j, wy in enumerate(y, 1):
            new.append(min(row[j] + 1, new[j - 1] + 1, row[j - 1] + (wx != wy)))
        row = new
    return row[-1]


def main() -> None:
    settings = get_settings()
    model = WhisperModel(
        settings.whisper_model,
        device=settings.whisper_device,
        compute_type=settings.whisper_compute_type,
    )
    clips = []
    with tempfile.TemporaryDirectory() as folder:
        for number, sentence in enumerate(SENTENCES):
            path = Path(folder) / f"clip{number}.wav"
            path.write_bytes(speak(sentence, settings.tts_url, settings.tts_voice))
            clips.append(decode_audio(str(path), sampling_rate=16000))

    def run(beam: int, samples: Any) -> tuple[float, str]:
        began = time.monotonic()
        segments, _ = model.transcribe(
            samples, language="en", beam_size=beam, condition_on_previous_text=False
        )
        text = " ".join(s.text.strip() for s in segments).strip()
        return (time.monotonic() - began) * 1000, text

    run(5, clips[0])  # warm-up, not counted
    reference = [run(5, clip)[1] for clip in clips]
    print(
        f"model={settings.whisper_model} compute={settings.whisper_compute_type} clips={len(clips)}"
    )
    print("beam  median_ms  slowest_ms  words_changed_vs_beam5 (of total words)")
    total_words = sum(len(t.split()) for t in reference)
    for beam in BEAMS:
        times, changed = [], 0
        for _ in range(ROUNDS):
            for clip, ref in zip(clips, reference, strict=True):
                ms, text = run(beam, clip)
                times.append(ms)
                if _ == 0:
                    changed += word_differences(ref, text)
        print(
            f"{beam:>4}  {statistics.median(times):>9.0f}  {max(times):>10.0f}  "
            f"{changed} of {total_words}"
        )


if __name__ == "__main__":
    main()
