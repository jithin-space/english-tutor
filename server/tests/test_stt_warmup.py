"""Start-up warm-up and the beam size of speech-to-text, with a fake Whisper model."""

import asyncio

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.main import create_app
from app.stt import FasterWhisperTranscriber

from .conftest import TOKEN, FakeSpeaker, FakeTranscriber, FakeTutor

np = pytest.importorskip("numpy")


class FakeModel:
    def __init__(self) -> None:
        self.calls: list[dict] = []

    def transcribe(self, samples, **kwargs):
        self.calls.append({"n": len(samples), **kwargs})
        return iter([]), None


def transcriber(beam: int = 5) -> tuple[FasterWhisperTranscriber, FakeModel]:
    t = FasterWhisperTranscriber("tiny", "cpu", "int8", beam)
    model = FakeModel()
    t._model = model  # already "loaded": no download, no heavy dependency
    return t, model


def test_warm_up_runs_the_model_once_on_silence_with_the_set_beam():
    t, model = transcriber(beam=1)
    asyncio.run(t.warm_up())
    assert model.calls == [
        {"n": 16000, "language": "en", "beam_size": 1, "condition_on_previous_text": False}
    ]


class Warmable(FakeTranscriber):
    def __init__(self, fail: bool = False) -> None:
        super().__init__()
        self.warmed = 0
        self.fail = fail

    async def warm_up(self) -> None:
        self.warmed += 1
        if self.fail:
            raise RuntimeError("no model")


def run_app(tmp_path, tr, **settings):
    cfg = Settings(api_token=TOKEN, data_dir=tmp_path, **settings)
    return create_app(cfg, transcriber=tr, tutor=FakeTutor(), speaker=FakeSpeaker())


def test_the_server_warms_speech_to_text_at_start_up(tmp_path):
    tr = Warmable()
    with TestClient(run_app(tmp_path, tr)) as c:
        assert c.get("/health").status_code == 200
    assert tr.warmed == 1


def test_warm_up_can_be_turned_off_and_a_failure_does_not_stop_the_server(tmp_path, caplog):
    off = Warmable()
    with TestClient(run_app(tmp_path / "a", off, whisper_warmup=False)):
        pass
    assert off.warmed == 0
    bad = Warmable(fail=True)
    with TestClient(run_app(tmp_path / "b", bad)) as c:
        assert c.get("/health").status_code == 200
    assert "warm-up failed" in caplog.text


def test_beam_size_is_a_setting_with_limits():
    assert Settings(api_token=TOKEN).whisper_beam_size == 5
    assert Settings(api_token=TOKEN, whisper_beam_size=1).whisper_beam_size == 1
    with pytest.raises(ValueError):
        Settings(api_token=TOKEN, whisper_beam_size=0)
