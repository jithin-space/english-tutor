import asyncio
from pathlib import Path

import pytest

from app.config import Settings
from app.pronunciation import PronunciationGate, ScorerUnavailable

from .conftest import TOKEN


class FakeScorer:
    def __init__(self, heard: str = "force", *, ready: bool = True, delay: float = 0.0) -> None:
        self.say, self.is_ready, self.delay = heard, ready, delay
        self.active = 0
        self.most_at_once = 0
        self.calls: list[tuple[str, str]] = []

    async def ready(self) -> bool:
        return self.is_ready

    async def heard(self, clip: Path, target: str) -> str:
        self.calls.append((clip.name, target))
        self.active += 1
        self.most_at_once = max(self.most_at_once, self.active)
        try:
            await asyncio.sleep(self.delay)
            return self.say
        finally:
            self.active -= 1


def gate(scorer, *, enabled=True, timeout=5.0):
    return PronunciationGate(scorer, enabled=enabled, timeout_seconds=timeout)


def test_it_is_off_by_default():
    settings = Settings(api_token=TOKEN)
    assert settings.pronunciation_enabled is False and settings.pronunciation_url is None


def test_off_or_no_scorer_is_never_available_and_never_called():
    scorer = FakeScorer()
    off = gate(scorer, enabled=False)
    assert asyncio.run(off.available()) is False
    with pytest.raises(ScorerUnavailable):
        asyncio.run(off.heard(Path("a.wav"), "foss"))
    assert scorer.calls == []
    assert asyncio.run(gate(None).available()) is False


def test_available_only_when_the_scorer_says_it_is_ready():
    assert asyncio.run(gate(FakeScorer(ready=True)).available()) is True
    assert asyncio.run(gate(FakeScorer(ready=False)).available()) is False


def test_a_broken_ready_check_means_not_available_not_an_error():
    class Broken(FakeScorer):
        async def ready(self) -> bool:
            raise ConnectionError("down")

    assert asyncio.run(gate(Broken()).available()) is False


def test_it_returns_what_was_heard():
    assert asyncio.run(gate(FakeScorer("deo special")).heard(Path("c.wav"), "geospatial")) == (
        "deo special"
    )


def test_only_one_clip_is_scored_at_a_time():
    scorer = FakeScorer(delay=0.02)
    g = gate(scorer)

    async def run():
        await asyncio.gather(*(g.heard(Path(f"{n}.wav"), "foss") for n in range(4)))

    asyncio.run(run())
    assert len(scorer.calls) == 4 and scorer.most_at_once == 1


def test_a_slow_clip_times_out_without_taking_the_server_down():
    with pytest.raises(ScorerUnavailable, match="too long"):
        asyncio.run(gate(FakeScorer(delay=1.0), timeout=0.05).heard(Path("c.wav"), "foss"))


def test_a_failing_scorer_becomes_scorer_unavailable():
    class Boom(FakeScorer):
        async def heard(self, clip: Path, target: str) -> str:
            raise ValueError("bad clip")

    with pytest.raises(ScorerUnavailable):
        asyncio.run(gate(Boom()).heard(Path("c.wav"), "foss"))
