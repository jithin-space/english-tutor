"""The pronunciation scorer, behind an interface (issue 74).

The real scorer (OpenPronounce) is slow and heavy: about 15 s per clip on a laptop CPU, one
or two wav2vec2 models of 1.2 GB each, and minutes to start. So it never runs in the live
loop. It is a separate service that loads its models when it starts, and this module is only
the narrow door to it: give it a clip and the word to listen for, get back the text the
recogniser heard. No score is returned or kept; the rule in `pronunciation_rules` uses the
heard text alone.

Everything here is optional. With `PRONUNCIATION_ENABLED` off, or the service not ready,
`PronunciationGate.available()` is false and the rest of the server behaves as before.
"""

import asyncio
import logging
from pathlib import Path
from typing import Protocol

log = logging.getLogger("english_tutor")


class ScorerUnavailable(RuntimeError):
    """The scorer is off, still loading, or failed. Callers treat it as 'no words'."""


class Scorer(Protocol):
    async def ready(self) -> bool:
        """True once the models are loaded. Cheap to call."""
        ...

    async def heard(self, clip: Path, target: str) -> str:
        """The text the recogniser heard for this clip of `target`. Raises ScorerUnavailable."""
        ...


class PronunciationGate:
    """Runs one clip at a time and keeps each call inside a time limit.

    One at a time so Whisper and Kokoro keep their CPU: the job is slow on purpose, and it
    must never block a session. A call that takes longer than the limit is dropped and raises
    ScorerUnavailable, so the caller can return the words found so far.
    """

    def __init__(self, scorer: Scorer | None, *, enabled: bool, timeout_seconds: float) -> None:
        self._scorer = scorer
        self._enabled = enabled and scorer is not None
        self._timeout = timeout_seconds
        self._one_at_a_time = asyncio.Lock()

    @property
    def enabled(self) -> bool:
        return self._enabled

    async def available(self) -> bool:
        """Enabled and ready. Never raises: a scorer that cannot answer is simply not ready."""
        if not self._enabled or self._scorer is None:
            return False
        try:
            return await asyncio.wait_for(self._scorer.ready(), timeout=5)
        except Exception:
            log.warning("The pronunciation scorer is not ready")
            return False

    async def heard(self, clip: Path, target: str) -> str:
        if not self._enabled or self._scorer is None:
            raise ScorerUnavailable("Pronunciation is off")
        async with self._one_at_a_time:
            try:
                return await asyncio.wait_for(
                    self._scorer.heard(clip, target), timeout=self._timeout
                )
            except ScorerUnavailable:
                raise
            except TimeoutError as exc:
                raise ScorerUnavailable("The scorer took too long") from exc
            except Exception as exc:
                log.exception("The pronunciation scorer failed")
                raise ScorerUnavailable("The scorer failed") from exc
