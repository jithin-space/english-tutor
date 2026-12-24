"""Saying the learner's name (issues 277, 278).

The voice (Kokoro) reads English letters well and other scripts badly, so the name is spoken
only when it can be written in English letters: the spelling the person gave for "How do you
say it?" or, failing that, the name itself when it already is. Otherwise Lily leaves it out.

The name never goes to Claude. Our own code adds "Hi Asha," in front of the opening line
after Claude has written it, and the stored line (which Claude sees again as history) has no
name in it."""

import re
from collections.abc import Hashable

SOUND_MAX = 40
_ENGLISH = re.compile(r"^[A-Za-z]+(?:[ '.\-]{1,2}[A-Za-z]+)*\.?$")
SOUND_MESSAGE = (
    "Please write it in English letters only, the way it sounds (for example Aanya or Ah-nya). "
    "1 to 40 characters."
)


def validate_name_sound(value: str) -> str:
    sound = " ".join(value.strip().replace("\u2019", "'").split())
    if not 1 <= len(sound) <= SOUND_MAX or not _ENGLISH.match(sound):
        raise ValueError(SOUND_MESSAGE)
    return sound


def spoken_name(display_name: str, name_sound: str | None) -> str | None:
    """What the voice should say for this person, or None when we cannot say it well."""
    if name_sound:
        return name_sound
    name = " ".join(display_name.split())
    if name and len(name) <= SOUND_MAX and _ENGLISH.match(name):
        return name
    return None


def written_name(display_name: str) -> str | None:
    """The name as the person wrote it, for the screen, when it is in English letters."""
    name = " ".join(display_name.split())
    return name if name and len(name) <= SOUND_MAX and _ENGLISH.match(name) else None


class DailyCap:
    """At most `limit` uses a day for each person: a guard against looping a voice route.
    In memory, so a restart resets it; that is enough for a guard."""

    MAX_KEYS = 10_000

    def __init__(self, limit: int) -> None:
        self.limit = limit
        self._seen: dict[Hashable, tuple[str, int]] = {}

    def allow(self, user_id: Hashable, today: str) -> bool:
        if len(self._seen) > self.MAX_KEYS:  # forget yesterday's callers
            self._seen = {k: v for k, v in self._seen.items() if v[0] == today}
        day, count = self._seen.get(user_id, (today, 0))
        if day != today:
            day, count = today, 0
        if count >= self.limit:
            return False
        self._seen[user_id] = (day, count + 1)
        return True


def greet_by_name(greeting: str, name: str | None) -> str:
    """Puts the name in front of an opening line. Without a name the line is unchanged."""
    if not name:
        return greeting
    first = name.split()[0]
    for hi in ("Hi, ", "Hi! ", "Hello, ", "Hello! "):
        if greeting.startswith(hi):
            return f"Hi {first}, {greeting[len(hi) :]}"
    return f"Hi {first}! {greeting}"
