"""Saying the learner's name (issues 277, 278).

The voice (Kokoro) reads English letters well and other scripts badly, so the name is spoken
only when it can be written in English letters: the spelling the person gave for "How do you
say it?" or, failing that, the name itself when it already is. Otherwise Lily leaves it out.

The name never goes to Claude. Our own code adds "Hi Asha," in front of the opening line
after Claude has written it, and the stored line (which Claude sees again as history) has no
name in it."""

import re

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


def greet_by_name(greeting: str, name: str | None) -> str:
    """Puts the name in front of an opening line. Without a name the line is unchanged."""
    if not name:
        return greeting
    first = name.split()[0]
    for hi in ("Hi, ", "Hi! ", "Hello, ", "Hello! "):
        if greeting.startswith(hi):
            return f"Hi {first}, {greeting[len(hi) :]}"
    return f"Hi {first}! {greeting}"
