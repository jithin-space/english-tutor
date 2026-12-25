"""What Lily says aloud on the Summary (issues 299, 301): all the text the page shows.

Built from the summary the server already has, with fixed rules and no extra Claude call, so a
talk with no mistakes still gets a kind, useful line. Each line carries a tag naming the part of
the page it is about, and the last one may carry the next useful action: the app scrolls to and
lights that part while the line plays, and never starts anything by itself. The app reads the
lines aloud with POST /speak; no audio is kept."""

import re
from typing import Literal

from .schemas import SessionSummary, SpokenLine

Tag = Literal[
    "summary.how_it_went", "summary.went_well", "summary.worth_fixing", "summary.next_step"
]
TAGS: tuple[str, ...] = (
    "summary.how_it_went",
    "summary.went_well",
    "summary.worth_fixing",
    "summary.next_step",
)
ACTIONS: tuple[str, ...] = ("practise_next", "go_home")
LINE_MAX = 600  # POST /speak takes 700 characters; a line stays well inside it
ERRORS_READ = 3  # the page shows three rows to practise
NO_MISTAKES = "No mistakes to fix this time."


def _tidy(text: str) -> str:
    return " ".join(text.split())


def _ended(text: str) -> str:
    return text if text[-1:] in ".!?…" else text + "."


def _chunks(sentences: list[str]) -> list[str]:
    """Whole sentences packed into lines of at most LINE_MAX characters. A sentence that is
    longer than that on its own is cut at a word, never in the middle of one."""
    lines: list[str] = []
    current = ""
    for sentence in sentences:
        while len(sentence) > LINE_MAX:
            cut = sentence[:LINE_MAX].rsplit(" ", 1)[0]
            cut = cut if cut else sentence[:LINE_MAX]
            if current:
                lines.append(current)
                current = ""
            lines.append(cut.rstrip(",;:") + "…")
            sentence = sentence[len(cut) :].strip()
        if current and len(current) + 1 + len(sentence) > LINE_MAX:
            lines.append(current)
            current = ""
        current = f"{current} {sentence}".strip()
    if current:
        lines.append(current)
    return lines


def _sentences(text: str) -> list[str]:
    flat = _tidy(text)
    if not flat:
        return []
    return [_ended(part) for part in re.split(r"(?<=[.!?])\s+", flat) if part]


def build(summary: SessionSummary) -> list[SpokenLine]:
    """All the text the Summary shows, in the order it is shown, as lines of whole sentences:
    how it went (the whole paragraph), what went well (every strength), what to practise (up to
    three rows, or "No mistakes"), and the next step. Never empty. The tags and actions are the
    same as before, so an older app reads the longer list without any change."""
    if not (
        _tidy(summary.summary)
        or any(_tidy(x) for x in summary.strengths)
        or summary.errors
        or any(x.strip() for x in summary.focus_next)
    ):
        return [SpokenLine(text="Well done today.", tag="summary.how_it_went", action="go_home")]
    lines: list[SpokenLine] = []

    def add(texts: list[str], tag: Tag) -> None:
        for text in texts:
            lines.append(SpokenLine(text=text, tag=tag))

    add(_chunks(_sentences(summary.summary)), "summary.how_it_went")
    strengths = [_ended(_tidy(x)) for x in summary.strengths if _tidy(x)]
    if strengths:
        add(_chunks(["What went well."] + strengths), "summary.went_well")
    if summary.errors:
        rows = [
            f"Practise this. You said: {_ended(_tidy(e.example))} Better: {_ended(_tidy(e.fix))}"
            for e in summary.errors[:ERRORS_READ]
        ]
        add(_chunks(rows), "summary.worth_fixing")
    else:
        add([NO_MISTAKES], "summary.worth_fixing")
    # The first focus area that has text; its reason and example are the ones at the same place.
    first = next((i for i, x in enumerate(summary.focus_next) if x.strip()), None)
    if first is not None:
        parts = [f"Next time: {_ended(_tidy(summary.focus_next[first]))}"]
        why = (summary.focus_why[first] if first < len(summary.focus_why) else "").strip()
        example = (
            summary.focus_example[first] if first < len(summary.focus_example) else ""
        ).strip()
        if why:
            parts.append(_ended(_tidy(why)))
        if example:
            parts.append(f"For example: {_ended(_tidy(example))}")
        add(_chunks(parts), "summary.next_step")
        lines[-1] = lines[-1].model_copy(update={"action": "practise_next"})
    else:
        lines[-1] = lines[-1].model_copy(update={"action": "go_home"})
    return lines
