"""Which words to practise, from what the speech recogniser heard (issue 76, lenient mode).

The scorer's number is never used: in the 13 Dec laptop run every word drill scored 76 to
89 even when the recogniser heard another word ("geospatial" as "deo special"), so a score
threshold would flag nothing useful. A word is flagged by **transcript mismatch**: the heard
text differs from the target word in at least two takes (in one session or across sessions),
the heard text is not an accepted variant for that word, and the word is not a very common
one. That is the whole rule; it keeps no audio and no learner sentences, only a target word
and the short text heard for it.
"""

import json
import re
from collections import Counter
from collections.abc import Iterable
from dataclasses import dataclass
from functools import lru_cache
from importlib import resources

MIN_MISMATCHED_TAKES = 2
MAX_WORDS = 5
_NOT_LETTERS = re.compile(r"[^a-z' ]+")


def normalise(text: str) -> str:
    """Lower case, letters and apostrophes only, one space between words."""
    return " ".join(_NOT_LETTERS.sub(" ", text.lower()).split())


@dataclass(frozen=True)
class Take:
    """One try at a target word: what it should be and the text the recogniser heard."""

    target: str
    heard: str


@dataclass(frozen=True)
class FlaggedWord:
    word: str
    mismatched_takes: int
    heard: str  # the heard text seen most often, for the hint ("I heard 'force'")


@dataclass(frozen=True)
class Lists:
    """The two data files, loaded once."""

    variants: dict[str, frozenset[str]]
    common: frozenset[str]


def load_variants(raw: str) -> dict[str, frozenset[str]]:
    data = json.loads(raw)
    found: dict[str, frozenset[str]] = {}
    for entry in data.get("variants", []):
        found[normalise(entry["word"])] = frozenset(normalise(x) for x in entry["accepted"])
    return found


def load_common(raw: str) -> frozenset[str]:
    return frozenset(
        normalise(line)
        for line in raw.splitlines()
        if line.strip() and not line.lstrip().startswith("#")
    )


@lru_cache(maxsize=1)
def default_lists() -> Lists:
    data = resources.files("app") / "data"
    return Lists(
        variants=load_variants((data / "accepted_variants.json").read_text("utf-8")),
        common=load_common((data / "common_words.txt").read_text("utf-8")),
    )


def is_match(take: Take, variants: dict[str, frozenset[str]]) -> bool:
    """True when the recogniser heard the target word, or an accepted variant of it."""
    target = normalise(take.target)
    heard = normalise(take.heard)
    if not target or not heard:
        return False  # nothing heard counts as a mismatch
    if target in heard.split() or heard == target:
        return True
    return any(
        accepted in heard.split() or accepted == heard for accepted in variants.get(target, ())
    )


def flag_words(
    takes: Iterable[Take],
    lists: Lists | None = None,
    *,
    min_takes: int = MIN_MISMATCHED_TAKES,
    limit: int = MAX_WORDS,
) -> list[FlaggedWord]:
    """The words to practise: most mismatched takes first, at most `limit` (0 is fine)."""
    lists = lists or default_lists()
    misses: dict[str, Counter[str]] = {}
    for take in takes:
        target = normalise(take.target)
        if not target or target in lists.common or is_match(take, lists.variants):
            continue
        misses.setdefault(target, Counter())[normalise(take.heard)] += 1
    flagged = [
        FlaggedWord(word, sum(heard.values()), heard.most_common(1)[0][0])
        for word, heard in misses.items()
        if sum(heard.values()) >= min_takes
    ]
    flagged.sort(key=lambda f: (-f.mismatched_takes, f.word))
    return flagged[:limit]
