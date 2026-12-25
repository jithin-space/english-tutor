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


def run_talks(load_check, monkeypatch, handler, limit, talks=3, turns=10):
    """Runs `talks` talks at once against a fake server with no network. Returns what the
    server saw (method and path, no bodies) and the timings."""
    import asyncio

    import httpx

    monkeypatch.setattr(load_check, "PAUSE", 0)
    seen: list[str] = []

    def record(request: httpx.Request) -> httpx.Response:
        seen.append(f"{request.method} {request.url.path}")
        return handler(request)

    async def go():
        paid = load_check.Paid(limit)
        timings = load_check.Timings()
        async with httpx.AsyncClient(
            base_url="http://test", transport=httpx.MockTransport(record)
        ) as client:
            await asyncio.gather(
                *(
                    load_check.talk(client, {}, [b"wav"], turns, paid, timings, n)
                    for n in range(talks)
                )
            )
        return paid, timings

    paid, timings = asyncio.run(go())
    return seen, paid, timings


def good_server(request):
    import httpx

    if request.url.path == "/sessions":
        return httpx.Response(201, json={"session_id": "s1"})
    lines = '{"type":"heard"}\n{"type":"audio"}\n{"type":"turn"}\n{"type":"done"}\n'
    return httpx.Response(200, content=lines.encode())


def paid_requests(seen):
    return [r for r in seen if r == "POST /sessions" or r.endswith("/turns/stream")]


def test_talks_never_make_more_paid_requests_than_the_limit(load_check, monkeypatch):
    seen, paid, timings = run_talks(load_check, monkeypatch, good_server, limit=5)
    assert len(paid_requests(seen)) == 5  # the start and the turns all count, exactly
    assert paid.used == 5
    assert timings.errors["stopped_at_paid_limit"] >= 1  # the limit cut a talk short
    assert len(seen) == 5  # nothing else is sent to a server that answers fine


def test_a_failed_paid_call_still_counts_against_the_limit(load_check, monkeypatch):
    import httpx

    def failing(request):
        if request.url.path == "/sessions":
            return good_server(request)
        return httpx.Response(500, json={"code": "boom"})

    seen, paid, timings = run_talks(load_check, monkeypatch, failing, limit=5)
    assert len(paid_requests(seen)) == 5
    assert timings.errors["http_500/boom"] >= 1
    assert timings.turns == 0


def test_a_talk_that_would_fit_does_not_report_a_cut(load_check, monkeypatch):
    seen, paid, timings = run_talks(
        load_check, monkeypatch, good_server, limit=36, talks=3, turns=10
    )
    assert len(paid_requests(seen)) == 33
    assert "stopped_at_paid_limit" not in timings.errors
    assert timings.turns == 30
