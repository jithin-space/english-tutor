"""The Progress page: four measures, a filler direction, and the mistakes with where each stands
(issue 194). Pure, so tests pass a fixed `today`.

Every measure says what it still needs instead of showing a number that means nothing: a week
with fewer than MIN_ANSWERS answers has no value, and a comparison needs MIN_WORDS words in both
weeks. Nothing here is a score, and fillers are only a direction."""

import re
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

from .patterns import label
from .schemas import (
    FillersDirection,
    FocusOut,
    Metric,
    MistakeProgress,
    ProgressOut,
    StartingPoint,
    Unlock,
)
from .stats import SessionActivity, local_day

MIN_ANSWERS = 5  # answers in a week before a per-answer measure means anything
MIN_WORDS = 100  # words in each of two weeks before the two are compared
FILLER_MIN_WORDS = 200  # words in each of two weeks before the filler direction is shown
MIN_TALKS_FOR_STATES = 3  # talks before a mistake is called working or fixed
FILLER_STEP = 0.15  # a fifth change smaller than this share counts as steady
FILLER_FLOOR = 0.5  # and so does a change smaller than this per 100 words
STARTING_TALKS = 3
_WORD = re.compile(r"[A-Za-z']+")


@dataclass(frozen=True)
class ProgressTurn:
    """One turn of a practice talk. `text` is only used to count words here, never returned."""

    at: datetime
    role: str  # "learner" or "tutor"
    text: str
    words: int
    session_id: str = ""


@dataclass(frozen=True)
class MistakeRow:
    pattern: str
    count: int
    status: str  # "active" or "fixed"
    example: str
    fix: str
    returned: bool
    last_seen: datetime


@dataclass
class _Week:
    answers: int = 0
    learner_words: int = 0
    tutor_words: int = 0
    vocabulary: set[str] | None = None

    def add(self, turn: ProgressTurn) -> None:
        if turn.role == "learner":
            self.answers += 1 if turn.words else 0
            self.learner_words += turn.words
            if self.vocabulary is None:
                self.vocabulary = set()
            self.vocabulary.update(w.lower() for w in _WORD.findall(turn.text))
        else:
            self.tutor_words += turn.words


def _words_per_answer(week: _Week) -> float | None:
    if week.answers < MIN_ANSWERS:
        return None
    return round(week.learner_words / week.answers, 1)


def _talking_share(week: _Week) -> float | None:
    total = week.learner_words + week.tutor_words
    if week.answers < MIN_ANSWERS or not total:
        return None
    return round(week.learner_words * 100 / total, 1)


def _different_words(week: _Week) -> float | None:
    if week.learner_words < MIN_WORDS or week.vocabulary is None:
        return None
    return float(len(week.vocabulary))


def _metric(
    fn: Callable[["_Week"], float | None],
    turns_by_day: dict[date, list[ProgressTurn]],
    today: date,
    need: str,
) -> Metric:
    """`fn` is one of the measures above, applied to a week and to each single day."""

    def week(first: int, last: int) -> _Week:
        w = _Week()
        for offset in range(last, first - 1, -1):
            for t in turns_by_day.get(today - timedelta(days=offset), []):
                w.add(t)
        return w

    now_week, before = week(0, 6), week(7, 13)
    value = fn(now_week)
    previous = fn(before)
    comparable = now_week.learner_words >= MIN_WORDS and before.learner_words >= MIN_WORDS
    delta = (
        round(value - previous, 1)
        if comparable and value is not None and previous is not None
        else None
    )
    series: list[float | None] = []
    for offset in range(6, -1, -1):
        day = _Week()
        for t in turns_by_day.get(today - timedelta(days=offset), []):
            day.add(t)
        series.append(fn(day) if day.answers else None)
    return Metric(
        value=value,
        previous=previous if comparable else None,
        delta=delta,
        series=series,
        need=None if value is not None else need,
    )


def _minutes_metric(sessions: list[SessionActivity], today: date, tz: ZoneInfo) -> Metric:
    def minutes(first: int, last: int) -> float:
        return round(
            sum(
                s.minutes
                for s in sessions
                if first <= (today - local_day(s.started_at, tz)).days <= last
            ),
            1,
        )

    series: list[float | None] = [minutes(o, o) for o in range(6, -1, -1)]
    value, previous = minutes(0, 6), minutes(7, 13)
    return Metric(
        value=value,
        previous=previous if previous else None,
        delta=round(value - previous, 1) if previous else None,
        series=series,
        need=None,
    )


def _fillers(sessions: list[SessionActivity], today: date, tz: ZoneInfo) -> FillersDirection:
    def window(first: int, last: int) -> tuple[int, int]:
        chosen = [
            s for s in sessions if first <= (today - local_day(s.started_at, tz)).days <= last
        ]
        return sum(s.learner_words for s in chosen), sum(s.fillers for s in chosen)

    words_now, fillers_now = window(0, 6)
    words_before, fillers_before = window(7, 13)
    if words_now < FILLER_MIN_WORDS or words_before < FILLER_MIN_WORDS:
        return FillersDirection(
            direction=None, need=f"{FILLER_MIN_WORDS} words in each of two weeks"
        )
    now_rate = fillers_now * 100 / words_now
    before_rate = fillers_before * 100 / words_before
    change = now_rate - before_rate
    if abs(change) < FILLER_FLOOR or abs(change) < before_rate * FILLER_STEP:
        return FillersDirection(direction="steady", need=None)
    return FillersDirection(direction="down" if change < 0 else "up", need=None)


def _state(row: MistakeRow) -> str:
    if row.status == "fixed":
        return "fixed"
    return "came_back" if row.returned else "working"


def pick_focus(mistakes: list[MistakeRow], talks: int) -> FocusOut | None:
    """The mistake to keep working on: one that came back first, then the most frequent
    active one, ties by the most recent. None before MIN_TALKS_FOR_STATES talks (the same
    wait as the Progress list) and when nothing is active. A fixed mistake never shows."""
    if talks < MIN_TALKS_FOR_STATES:
        return None
    active = [r for r in mistakes if _state(r) != "fixed"]
    if not active:
        return None
    top = min(active, key=lambda r: (_state(r) != "came_back", -r.count, -r.last_seen.timestamp()))
    came_back = _state(top) == "came_back"
    talks_word = "talk" if top.count == 1 else "talks"
    return FocusOut(
        pattern=top.pattern,
        title=label(top.pattern),
        state="came_back" if came_back else "working",
        why=f"It came back in {top.count} {talks_word}."
        if came_back
        else f"You made this in {top.count} {talks_word}.",
        example=top.example,
        fix=top.fix,
        talks=top.count,
    )


def _starting_point(sessions: list[SessionActivity], tz: ZoneInfo) -> StartingPoint | None:
    if not sessions:
        return None
    first = sessions[:STARTING_TALKS]
    return StartingPoint(
        since=local_day(sessions[0].started_at, tz),
        talks=len(first),
        words=sum(s.learner_words for s in first),
    )


def compute_progress(
    sessions: list[SessionActivity],
    turns: list[ProgressTurn],
    mistakes: list[MistakeRow],
    today: date,
    tz: ZoneInfo,
) -> ProgressOut:
    by_day: dict[date, list[ProgressTurn]] = {}
    for t in turns:
        at = t.at if t.at.tzinfo else t.at.replace(tzinfo=UTC)
        by_day.setdefault(at.astimezone(tz).date(), []).append(t)

    talks = len(sessions)
    shown = talks >= MIN_TALKS_FOR_STATES
    order = {"came_back": 0, "working": 1, "fixed": 2}
    rows = sorted(mistakes, key=lambda r: (order[_state(r)], -r.count, -r.last_seen.timestamp()))
    now_week, before = _Week(), _Week()
    for offset in range(0, 7):
        for t in by_day.get(today - timedelta(days=offset), []):
            now_week.add(t)
    for offset in range(7, 14):
        for t in by_day.get(today - timedelta(days=offset), []):
            before.add(t)
    trends_ready = now_week.learner_words >= MIN_WORDS and before.learner_words >= MIN_WORDS
    filler = _fillers(sessions, today, tz)
    more = max(MIN_TALKS_FOR_STATES - talks, 0)
    return ProgressOut(
        starting_point=_starting_point(sessions, tz),
        talking_share=_metric(_talking_share, by_day, today, f"{MIN_ANSWERS} answers this week"),
        words_per_answer=_metric(
            _words_per_answer, by_day, today, f"{MIN_ANSWERS} answers this week"
        ),
        different_words=_metric(_different_words, by_day, today, f"{MIN_WORDS} words this week"),
        practice_minutes=_minutes_metric(sessions, today, tz),
        fillers=filler,
        unlocks=[
            Unlock(
                id="trends",
                unlocked=trends_ready,
                need=None if trends_ready else f"{MIN_WORDS} words in each of two weeks",
            ),
            Unlock(
                id="fillers",
                unlocked=filler.direction is not None,
                need=filler.need,
            ),
            Unlock(
                id="mistakes",
                unlocked=shown,
                need=None if shown else f"{more} more talk{'s' if more != 1 else ''}",
            ),
        ],
        mistakes=[
            MistakeProgress(
                pattern=r.pattern,
                label=label(r.pattern),
                example=r.example,
                fix=r.fix,
                state=_state(r),
                talks=r.count,
            )
            for r in rows[:6]
        ]
        if shown
        else [],
    )
