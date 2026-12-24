"""The spoken guide on the onboarding pages (issue 279, join-flow spec section 11).

Every line is fixed text, so the server makes each audio file once, keeps it on disk and serves
the same bytes to everyone: nothing from the learner is sent or stored. The pages come before
sign-in, so these routes are public. The consent clip reads the text the app shows, so the app
sends that text; it is capped in size and in tries per address, and cached by its words."""

import hashlib
from pathlib import Path

CONSENT_MAX_CHARS = 1500
MAX_CLIPS = 300  # files kept in data/guide; the oldest go first
CONSENT_TRIES_PER_DAY = 10  # new consent texts one address may ask for; a cached one is free

NAME_ERROR = "Please use letters only. Numbers and symbols cannot be spoken."

LINES: dict[str, str] = {
    "join": (
        "Scan the QR code you were given. Or tap Type, and enter the address and the code. "
        "Then tap Join."
    ),
    "join_confirm": "Check the server, then tap Join if you trust who runs it.",
    "youre_in": (
        "You're in. A few quick questions, then we can talk. Tap Continue when you are ready."
    ),
    "name": (
        "Type the name you would like me to use. Letters, spaces and dashes are fine. "
        "Then tap Continue."
    ),
    "tutor": "This is your tutor. Keep the name, or pick another one. Then tap Continue.",
    "why": "Pick up to three reasons, then tap Continue. If yours is not here, choose Other.",
    "work": (
        "Tap the kind of work you do, then tap Continue. "
        "Or choose Something else, and type your own."
    ),
    "level": (
        "Tap the sentence that sounds most like you, then tap Continue. There is no wrong answer."
    ),
    "age": "Pick your age group, then tap Continue. You can also skip this.",
    "guide": (
        "That is all there is to it. Tap the button, or hold it, and speak. "
        "Tap again, or let go, to send. I will answer, and gently fix one or two things. "
        "Tap Let's start talking when you are ready."
    ),
    "error_name_letters": NAME_ERROR,
}

CONSENT_CLOSING = "If you agree, tick both boxes, then tap Continue."


def consent_line(shown_text: str, closing: bool = True) -> str:
    """What the consent clip says: the shown title and lines exactly, then a closing line that
    does not push anyone to agree. An opened line is read alone, without the closing."""
    text = " ".join(shown_text.split())
    return f"{text} {CONSENT_CLOSING}" if closing else text


def cache_path(directory: Path, text: str, audio_format: str, voice: str) -> Path:
    """One file per words and voice: a new voice or speed makes new files by itself."""
    digest = hashlib.sha256(f"{voice}\n{audio_format}\n{text}".encode()).hexdigest()[:40]
    return directory / f"{digest}.{audio_format}"


def trim(directory: Path, keep: int = MAX_CLIPS) -> int:
    """Deletes the oldest clips above `keep`, so the folder cannot fill the disk. Returns how
    many were removed."""
    files = sorted(directory.glob("*.*"), key=lambda p: p.stat().st_mtime)
    surplus = files[: max(len(files) - keep, 0)]
    for path in surplus:
        path.unlink(missing_ok=True)
    return len(surplus)
