"""What Lily says aloud on the Summary (issues 299, 301): one or two short sentences.

Built from the summary the server already has, with fixed rules and no extra Claude call, so a
talk with no mistakes still gets a kind, useful line. Each line carries a tag naming the part of
the page it is about, and the last one may carry the next useful action: the app scrolls to and
lights that part while the line plays, and never starts anything by itself. The app reads the
lines aloud with POST /speak; no audio is kept."""

import re

from .schemas import SessionSummary, SpokenLine

TAGS: tuple[str, ...] = (
    "summary.how_it_went",
    "summary.went_well",
    "summary.worth_fixing",
    "summary.next_step",
)
ACTIONS: tuple[str, ...] = ("practise_next", "go_home")
LINE_MAX = 160


def _sentence(text: str) -> str:
    """The first sentence of `text`, tidied and cut to LINE_MAX, ending in a full stop."""
    flat = " ".join(text.split())
    first = re.split(r"(?<=[.!?])\s", flat, maxsplit=1)[0]
    if len(first) > LINE_MAX:
        first = first[: LINE_MAX - 1].rsplit(" ", 1)[0].rstrip(",;:") + "…"
    return first if first[-1:] in ".!?…" else first + "."


def build(summary: SessionSummary) -> list[SpokenLine]:
    """Two lines at most: how it went (or, with no mistakes, a kind note and what was good),
    then the next step. Never empty."""
    lines: list[SpokenLine] = []
    opener = _sentence(summary.summary) if summary.summary.strip() else ""
    if summary.errors:
        if opener:
            lines.append(SpokenLine(text=opener, tag="summary.how_it_went"))
    else:
        good = _sentence(summary.strengths[0]) if summary.strengths else opener
        lead = "No mistakes to fix this time."
        lines.append(
            SpokenLine(
                text=f"{lead} {good}".strip() if good else f"{lead} Well done.",
                tag="summary.went_well",
            )
        )
    if summary.focus_next and summary.focus_next[0].strip():
        lines.append(
            SpokenLine(
                text=f"Next time: {_sentence(summary.focus_next[0])}",
                tag="summary.next_step",
                action="practise_next",
            )
        )
    elif lines:
        lines[-1] = lines[-1].model_copy(update={"action": "go_home"})
    if not lines:
        lines.append(
            SpokenLine(text="Well done today.", tag="summary.how_it_went", action="go_home")
        )
    return lines
