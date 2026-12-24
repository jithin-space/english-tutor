"""Three words for today (issue 198): picked for the learner, ticked when they say them.

The words come from a vetted list (`data/words.json`: plain, common words, no rare ones), not
from Claude, so nothing odd can reach a learner. A day's three words are fixed for the learner's
day, not repeated within REPEAT_DAYS, and fitted to their level and what they do (work, money,
travel). A word is ticked once the learner says it (or a normal form of it) in their own
transcript; Lily saying it does not count. Only the word and the day are stored, never a
sentence."""

import hashlib
import json
import re
from dataclasses import dataclass
from datetime import date, datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

DEFAULT_FILE = Path(__file__).parent / "data" / "words.json"
WORDS_PER_DAY = 3
REPEAT_DAYS = 14
_LEVELS = {"beginner": 1, "intermediate": 2, "advanced": 3}


@dataclass(frozen=True)
class Word:
    word: str
    meaning: str
    example: str
    level: int
    tags: tuple[str, ...]


def load(path: Path | None = None) -> tuple[Word, ...]:
    raw = json.loads((path or DEFAULT_FILE).read_text(encoding="utf-8"))["words"]
    words = tuple(
        Word(w["word"].lower(), w["meaning"], w["example"], int(w["level"]), tuple(w["tags"]))
        for w in raw
    )
    if len({w.word for w in words}) != len(words):
        raise ValueError("A word is listed twice")
    return words


_pack: tuple[Word, ...] | None = None
_enabled = True
_tz = ZoneInfo("UTC")


def configure(enabled: bool, tz: ZoneInfo) -> None:
    """Set when the app starts: the WORDS_ENABLED switch and the day's time zone."""
    global _enabled, _tz
    _enabled, _tz = enabled, tz


def enabled() -> bool:
    return _enabled


def today(now: datetime) -> str:
    return day_key(now, _tz)


def current() -> tuple[Word, ...]:
    global _pack
    if _pack is None:
        _pack = load()
    return _pack


def find(word: str) -> Word | None:
    return next((w for w in current() if w.word == word), None)


def day_key(now: datetime, tz: ZoneInfo) -> str:
    """The learner's calendar day, like 2026-12-24."""
    return now.astimezone(tz).date().isoformat()


def days_back(day: str, days: int) -> str:
    return (date.fromisoformat(day) - timedelta(days=days)).isoformat()


def pick(
    user_id: int,
    day: str,
    level: str | None,
    interest_words: set[str],
    recent: set[str],
    pack: tuple[Word, ...] | None = None,
) -> list[Word]:
    """Three words for one learner's day: not seen in the last REPEAT_DAYS, not above their
    level (one step above only to fill up), those that fit their work first, and a stable
    order for the same person and day."""
    from .suggest import KEYWORDS  # the same tag keywords the cards use

    pack = pack or current()
    top = _LEVELS.get(level or "", 2)
    fits = {t for t, keys in KEYWORDS.items() if interest_words & set(keys)}

    def order(w: Word) -> tuple[int, int, str]:
        return (
            0 if fits & set(w.tags) else 1,
            0 if w.level <= top else 1,
            hashlib.sha256(f"{user_id}:{day}:{w.word}".encode()).hexdigest(),
        )

    fresh = sorted((w for w in pack if w.word not in recent and w.level <= top + 1), key=order)
    return fresh[:WORDS_PER_DAY]


def _forms(word: str) -> set[str]:
    """The word and its normal forms: deadline, deadlines; agree, agreed, agreeing, agrees;
    carry, carries, carried."""
    forms = {word, word + "s", word + "es", word + "ed", word + "ing", word + "d"}
    if word.endswith("e"):
        forms |= {word[:-1] + "ing", word + "r", word + "rs"}
    if word.endswith("y"):
        forms |= {word[:-1] + "ies", word[:-1] + "ied"}
    if word.endswith("ise"):  # apologise / apologize
        forms |= {word[:-3] + "ize", word[:-3] + "izes", word[:-3] + "ized", word[:-3] + "izing"}
    if re.search(r"[^aeiou][aeiou][^aeiouwy]$", word):  # plan -> planned
        forms |= {word + word[-1] + "ed", word + word[-1] + "ing"}
    return forms


def said(text: str, words: list[str]) -> list[str]:
    """Which of `words` the learner said in `text`, by whole word and normal form."""
    spoken = set(re.findall(r"[a-z']+", text.lower()))
    return [w for w in words if spoken & _forms(w)]
