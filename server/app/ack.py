"""Short spoken acknowledgements, played while the tutor is still thinking (issue #28).

After the learner's words are transcribed, the tutor needs about 2.5 s to write and speak its
first sentence. Playing "Mm-hm." in the meantime makes the pause feel like listening. The clips
are made once, with the same voice and speed as the tutor, and kept in memory. None of them
judges the answer ("Great!", "Good point"): the tutor has not read it yet.
"""

import asyncio
import logging
import random
from collections.abc import Callable

from .tts import Speaker

log = logging.getLogger(__name__)

# Only two neutral clips. "Let me think." and the like sounded awkward after simple answers, and
# the real words come 1 to 3 s after the clip ends (Srinath's numbers, 24 Dec), so the switch is
# off by default and the app's thinking look covers the wait (#312).
PHRASES = ("Mm-hm.", "Okay.")
MIN_WORDS = 3  # "Yes." or "Hello" gets no acknowledgement: it would sound odd
_RETRY_SECONDS = 5.0
_ATTEMPTS = 12  # the speech server may still be starting


class Acknowledger:
    def __init__(
        self,
        speaker: Speaker,
        phrases: tuple[str, ...] = PHRASES,
        choose: Callable[[list[int]], int] = random.choice,
    ) -> None:
        self._speaker = speaker
        self._phrases = phrases
        self._choose = choose
        self._clips: dict[int, bytes] = {}
        self._last: int | None = None

    @property
    def audio_format(self) -> str:
        return self._speaker.audio_format

    async def prepare(self) -> None:
        """Makes every clip, retrying while the speech server starts. Never raises."""
        for attempt in range(_ATTEMPTS):
            for number, phrase in enumerate(self._phrases):
                if number in self._clips:
                    continue
                try:
                    self._clips[number] = await self._speaker.speak(phrase)
                except Exception:  # a cancelled task raises CancelledError: passes through
                    log.warning("Acknowledgement clip not ready (attempt %d)", attempt + 1)
                    break
            else:
                log.info("Acknowledgement clips ready: %d", len(self._clips))
                return
            await asyncio.sleep(_RETRY_SECONDS)
        log.warning(
            "Acknowledgements: only %d of %d clips made", len(self._clips), len(self._phrases)
        )

    def pick(self, transcript: str) -> bytes | None:
        """A clip other than the last one used, or None for a very short turn or no clips yet."""
        if len(transcript.split()) < MIN_WORDS or not self._clips:
            return None
        options = [n for n in self._clips if n != self._last] or list(self._clips)
        self._last = self._choose(options)
        return self._clips[self._last]
