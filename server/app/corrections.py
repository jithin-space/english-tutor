"""Tidies the corrections the tutor model returns before they are saved or shown.

The learner's words come from speech-to-text, which has no reliable punctuation or capital
letters, so a difference in those alone is never a mistake. The app shows a correction as
"corrected, not original", so each side should hold only the words that change.
"""

import re

from .schemas import Correction

_EDGE = " \t\n.,;:!?\"'()"


def _key(word: str) -> str:
    return re.sub(r"[^\w']", "", word).lower()


def _tidy(words: list[str]) -> str:
    return " ".join(words).strip(_EDGE)


def tidy_correction(correction: Correction) -> Correction | None:
    """Returns the correction cut down to the changed words, or None if only punctuation or
    capitals differ."""
    old = correction.original.split()
    new = correction.corrected.split()
    old_keys = [_key(w) for w in old]
    new_keys = [_key(w) for w in new]
    old_keys = [k for k in old_keys if k]
    if [k for k in new_keys if k] == old_keys:
        return None
    # Drop words that are the same at both ends, but keep one so neither side ends up empty.
    start = 0
    while start < min(len(old), len(new)) and _key(old[start]) == _key(new[start]):
        start += 1
    end = 0
    while end < min(len(old), len(new)) - start and _key(old[len(old) - 1 - end]) == _key(
        new[len(new) - 1 - end]
    ):
        end += 1
    old_end, new_end = len(old) - end, len(new) - end
    if start == old_end or start == new_end:  # one side is empty: take a neighbour
        if end:
            old_end, new_end = old_end + 1, new_end + 1
        elif start:
            start -= 1
    original = _tidy(old[start:old_end])
    corrected = _tidy(new[start:new_end])
    if not original or not corrected:
        return correction
    return correction.model_copy(update={"original": original, "corrected": corrected})


def tidy_corrections(corrections: list[Correction]) -> list[Correction]:
    return [c for c in (tidy_correction(c) for c in corrections) if c is not None]
