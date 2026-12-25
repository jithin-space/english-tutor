"""The load check script (issue 115): its budget, its numbers and the WAV conversion."""

import importlib.util
import io
import wave
from pathlib import Path

import pytest

SCRIPT = Path(__file__).resolve().parent.parent / "scripts" / "load_check.py"


@pytest.fixture(scope="module")
def load_check():
    spec = importlib.util.spec_from_file_location("load_check", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_the_paid_limit_stops_at_the_number_asked_for(load_check):
    paid = load_check.Paid(3)
    assert [paid.take() for _ in range(5)] == [True, True, True, False, False]
    assert paid.used == 3


def test_the_report_gives_median_and_slowest_and_no_text(load_check, capsys):
    timings = load_check.Timings(turns=3)
    timings.heard = [1.0, 2.0, 9.0]
    timings.first_sound = [3.0, 4.0, 5.0]
    timings.whole = [6.0, 7.0, 8.0]
    timings.errors["http_502/tutor_refused"] += 1
    load_check.report("Test", timings)
    out = capsys.readouterr().out
    assert "median 2.0 s, slowest 9.0 s (n=3)" in out
    assert "http_502/tutor_refused x1" in out


def test_a_recording_is_turned_into_16k_mono_wav(load_check):
    av = pytest.importorskip("av")
    np = pytest.importorskip("numpy")
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:  # a 24 kHz source, as the voice gives
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(24000)
        wav.writeframes((np.sin(np.arange(24000) / 10) * 8000).astype("int16").tobytes())
    assert av.__name__ == "av"
    result = load_check.to_wav(buffer.getvalue())
    with wave.open(io.BytesIO(result)) as wav:
        assert (wav.getnchannels(), wav.getframerate(), wav.getsampwidth()) == (1, 16000, 2)
        assert 15000 <= wav.getnframes() <= 17000  # one second
