"""Wording tips: gentle notes on how a request is phrased, in words only (issue 265).

Claude may note, at the end of a role-play for a work, client or stranger situation, a sentence of
the learner's that was too blunt for it, with a friendlier way to say it. One note is nothing: a
tip shows only when the same kind of note appears in at least MIN_TALKS different talks among the
last LOOKBACK talks, at most once every COOLDOWN_DAYS, never after "Not for me", and never when the
learner turned wording tips off. The tip never judges how the learner sounded: only their words."""

from dataclasses import dataclass
from datetime import datetime, timedelta

# Situation cards with one of these tags ask for polite wording; a chat with a friend does not.
TONE_TAGS = frozenset({"work", "client", "career", "money", "travel"})
MIN_TALKS = 5
LOOKBACK = 10
COOLDOWN_DAYS = 14
EXAMPLE_MAX = 100


@dataclass(frozen=True)
class ToneKind:
    id: str
    title: str
    why: str
    step_title: str
    topic: str  # what the talk is about when the learner taps "Practise this"


KINDS: dict[str, ToneKind] = {
    "soften_requests": ToneKind(
        "soften_requests",
        "Softer requests",
        "In your last few talks, some requests were short and direct. In a work or customer "
        "setting, a softer way to ask sounds friendlier.",
        "Practise softer requests",
        "Asking politely at work: a request, with please and could you",
    ),
    "thank_and_close": ToneKind(
        "thank_and_close",
        "Thanks at the end",
        "In your last few talks, some conversations ended without a thank you. A short thanks "
        "at the end sounds warm in a work or customer setting.",
        "Practise a warm ending",
        "Closing a work or customer call with a warm thank you",
    ),
    "soften_disagreement": ToneKind(
        "soften_disagreement",
        "Gentler disagreement",
        "In your last few talks, some answers disagreed very directly. A gentle opener makes "
        "it easier for the other person to listen.",
        "Practise gentle disagreement",
        "Disagreeing politely at work with a gentle opener",
    ),
}

ToneKindId = str  # one of KINDS; the Claude schema restricts it with a Literal


@dataclass(frozen=True)
class NoteRow:
    kind: str
    session_id: str
    example: str
    better: str
    at: datetime


def pick_tip(
    notes: list[NoteRow],
    recent_session_ids: list[str],
    dismissed: set[str],
    last_shown: datetime | None,
    now: datetime,
) -> NoteRow | None:
    """The note to turn into a tip, or None. `notes` are the learner's notes, `recent_session_ids`
    their last talks (newest first). Returns the newest note of the kind that shows in most of
    those talks, when at least MIN_TALKS of them have one."""
    if last_shown is not None and now - last_shown < timedelta(days=COOLDOWN_DAYS):
        return None
    recent = set(recent_session_ids[:LOOKBACK])
    talks: dict[str, set[str]] = {}
    for n in notes:
        if n.kind in KINDS and n.kind not in dismissed and n.session_id in recent:
            talks.setdefault(n.kind, set()).add(n.session_id)
    ready = {k: len(v) for k, v in talks.items() if len(v) >= MIN_TALKS}
    if not ready:
        return None
    best = max(ready, key=lambda k: (ready[k], k))
    return max((n for n in notes if n.kind == best), key=lambda n: n.at)
