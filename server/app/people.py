"""The numbers behind the admin People page (issues #232 to #234).

Everything here is a count, a date, a duration or the name of a mistake type. Nothing a person
said, no example sentence or fix, no goal, job or interest ever reaches these structures: the
Store queries they are built from do not select that text. The only free text on the page is
the feedback a person sent on purpose, which the page shows separately.
"""

from dataclasses import dataclass, field
from datetime import UTC, date, datetime, timedelta
from typing import Literal
from zoneinfo import ZoneInfo

from . import cost
from .config import Settings
from .metrics import Sample, percentile
from .stats import current_streak, local_day
from .store import (
    FeedbackRecord,
    MistakeRecord,
    PersonAccount,
    PersonSession,
    SpeechTotals,
    Store,
)

# One bar is the minutes of a day; 20 minutes fills it (Arjun's spec).
FULL_BAR_MINUTES = 20
# A failed share only means something with a few turns behind it.
MIN_TURNS_FOR_FAILED_CHIP = 5
DETAIL_DAYS = 30
MISTAKE_ROWS = 5
FEEDBACK_ROWS = 10
# A mistake type not corrected for this many days counts as fixed.
FIXED_AFTER_DAYS = 14

ChipKind = Literal["quiet", "failing", "near_limit", "no_consent", "old_consent"]
Trend = Literal["fewer", "same", "more"]


@dataclass(frozen=True)
class Chip:
    kind: ChipKind
    text: str


@dataclass
class PersonRow:
    user_id: int
    name: str
    disabled: bool
    joined: date
    last_practice: date | None
    days_practised: int
    minutes: int
    streak: int
    turns: int
    failed: int
    failed_percent: float | None  # None: no turns in the range
    p95_ms: int | None
    cost_usd: float | None
    consent_version: int | None
    phones: int
    last_seen: datetime | None
    bars: list[float]  # minutes per day, oldest first, one per day of the range
    today_turns: int
    daily_limit: int
    chips: list[Chip] = field(default_factory=list)


@dataclass(frozen=True)
class MistakeTrend:
    pattern: str
    before: int  # corrections in the 7 days before the last 7
    now: int  # corrections in the last 7 days
    trend: Trend
    fixed: bool


@dataclass(frozen=True)
class RatePair:
    before: float | None  # fillers and restarts per 100 words, the week before
    now: float | None
    trend: Trend | None


@dataclass
class PersonDetail:
    row: PersonRow
    practised_today: bool
    bars: list[tuple[date, float]]  # minutes per day since joining, at most 30 days
    mistakes: list[MistakeTrend]
    speech: RatePair
    feedback: list[FeedbackRecord]
    consent_at: datetime | None


@dataclass(frozen=True)
class Inputs:
    """Everything the People page reads, fetched once."""

    accounts: list[PersonAccount]
    sessions: list[PersonSession]
    samples: list[Sample]
    calls: list[cost.CallRecord]
    turns_today: dict[int, int]


def fetch(store: Store, settings: Settings, since: datetime, today_start: datetime) -> Inputs:
    return Inputs(
        accounts=store.admin_people_accounts(),
        sessions=store.admin_people_sessions(settings.practice_min_turns),
        samples=store.admin_metric_samples(since),
        calls=store.admin_claude_calls(since),
        turns_today=store.admin_learner_turns_by_person(today_start),
    )


def _aware(moment: datetime) -> datetime:
    return moment if moment.tzinfo else moment.replace(tzinfo=UTC)


def attention_chips(
    *,
    settings: Settings,
    today: date,
    joined: date,
    last_practice: date | None,
    disabled: bool,
    turns: int,
    failed_percent: float | None,
    today_turns: int,
    daily_limit: int,
    consent_version: int | None,
) -> list[Chip]:
    """The marks on a People row (issue #234). A person who is turned off gets none."""
    if disabled:
        return []
    chips: list[Chip] = []
    reference = last_practice or joined
    quiet_days = (today - reference).days
    if quiet_days >= settings.attention_quiet_days:
        chips.append(Chip("quiet", f"Quiet {quiet_days} days"))
    if (
        failed_percent is not None
        and turns >= MIN_TURNS_FOR_FAILED_CHIP
        and failed_percent > settings.attention_failed_percent
    ):
        chips.append(Chip("failing", f"Failing {round(failed_percent)}%"))
    if daily_limit > 0 and today_turns * 100 >= daily_limit * settings.attention_limit_percent:
        chips.append(Chip("near_limit", f"Near limit {today_turns}/{daily_limit}"))
    if settings.require_consent:
        if consent_version is None:
            chips.append(Chip("no_consent", "No consent yet"))
        elif 0 < consent_version < settings.consent_version:
            chips.append(Chip("old_consent", "Old consent"))
    return chips


def _bars(minutes_by_day: dict[date, float], today: date, days: int) -> list[float]:
    return [
        round(minutes_by_day.get(today - timedelta(days=n), 0.0), 1)
        for n in range(days - 1, -1, -1)
    ]


def build_people(
    data: Inputs, settings: Settings, now: datetime, days: int, prices: cost.Prices
) -> list[PersonRow]:
    """One row per account, in account order. Works for a person with no sessions."""
    tz: ZoneInfo = settings.timezone
    today = local_day(now, tz)
    first = today - timedelta(days=days - 1)
    sessions_by: dict[int, list[PersonSession]] = {}
    for s in data.sessions:
        sessions_by.setdefault(s.user_id, []).append(s)
    samples_by: dict[int, list[Sample]] = {}
    for sample in data.samples:
        samples_by.setdefault(sample.user_id, []).append(sample)
    calls_by: dict[int, list[cost.CallRecord]] = {}
    for call in data.calls:
        calls_by.setdefault(call.user_id, []).append(call)

    rows: list[PersonRow] = []
    for account in data.accounts:
        mine = sessions_by.get(account.id, [])
        by_day: dict[date, float] = {}
        practice_days: set[date] = set()
        for s in mine:
            day = local_day(s.activity.started_at, tz)
            practice_days.add(day)
            by_day[day] = by_day.get(day, 0.0) + s.activity.minutes
        in_range = {d for d in practice_days if d >= first}
        samples = samples_by.get(account.id, [])
        failed = sum(1 for x in samples if x.failed)
        ok_totals = [x.total_ms for x in samples if not x.failed and x.total_ms is not None]
        failed_percent = round(failed * 100 / len(samples), 1) if samples else None
        limit = (
            account.daily_limit
            if account.daily_limit is not None
            else settings.user_daily_turn_limit
        )
        today_turns = data.turns_today.get(account.id, 0)
        joined = local_day(account.created_at, tz)
        last_practice = max(practice_days) if practice_days else None
        row = PersonRow(
            user_id=account.id,
            name=account.display_name,
            disabled=account.disabled,
            joined=joined,
            last_practice=last_practice,
            days_practised=len(in_range),
            minutes=round(sum(m for d, m in by_day.items() if d >= first)),
            streak=current_streak(practice_days, today),
            turns=len(samples),
            failed=failed,
            failed_percent=failed_percent,
            p95_ms=percentile(ok_totals, 0.95),
            cost_usd=cost.usd(calls_by.get(account.id, []), prices),
            consent_version=account.consent_version,
            phones=account.phones,
            last_seen=account.last_seen,
            bars=_bars(by_day, today, days),
            today_turns=today_turns,
            daily_limit=limit,
        )
        row.chips = attention_chips(
            settings=settings,
            today=today,
            joined=joined,
            last_practice=last_practice,
            disabled=account.disabled,
            turns=row.turns,
            failed_percent=failed_percent,
            today_turns=today_turns,
            daily_limit=limit,
            consent_version=account.consent_version,
        )
        rows.append(row)
    return rows


def sort_rows(rows: list[PersonRow], order: Literal["look", "last", "cost"]) -> list[PersonRow]:
    """`look`: people with marks first, then the most recent practice. `last`: most recent
    first, people who never practised last. `cost`: highest first."""
    newest = date.min
    if order == "cost":
        return sorted(rows, key=lambda r: (-(r.cost_usd or 0.0), r.name.lower()))
    if order == "last":
        return sorted(
            rows, key=lambda r: (-(r.last_practice or newest).toordinal(), r.name.lower())
        )
    return sorted(
        rows,
        key=lambda r: (not r.chips, -(r.last_practice or newest).toordinal(), r.name.lower()),
    )


def _trend(before: float, now: float) -> Trend:
    if now < before:
        return "fewer"
    if now > before:
        return "more"
    return "same"


def _rate(totals: SpeechTotals) -> float | None:
    if totals.words <= 0:
        return None
    return round((totals.fillers + totals.restarts) * 100 / totals.words, 1)


def build_person(
    store: Store,
    settings: Settings,
    row: PersonRow,
    sessions: list[PersonSession],
    now: datetime,
    consent_at: datetime | None,
) -> PersonDetail:
    """The detail page of one person (issue #233). `row` comes from `build_people`."""
    tz: ZoneInfo = settings.timezone
    today = local_day(now, tz)
    by_day: dict[date, float] = {}
    for s in sessions:
        if s.user_id == row.user_id:
            day = local_day(s.activity.started_at, tz)
            by_day[day] = by_day.get(day, 0.0) + s.activity.minutes
    start = max(row.joined, today - timedelta(days=DETAIL_DAYS - 1))
    span = (today - start).days + 1
    bars = [
        (start + timedelta(days=n), round(by_day.get(start + timedelta(days=n), 0.0), 1))
        for n in range(span)
    ]

    week = timedelta(days=7)
    counts_now = store.admin_mistake_counts(row.user_id, now - week, now + timedelta(seconds=1))
    counts_before = store.admin_mistake_counts(row.user_id, now - 2 * week, now - week)
    recent = store.admin_mistake_counts(
        row.user_id, now - timedelta(days=FIXED_AFTER_DAYS), now + timedelta(seconds=1)
    )
    mistakes: list[MistakeTrend] = []
    records: list[MistakeRecord] = store.admin_mistake_types(row.user_id)
    for record in records[:MISTAKE_ROWS]:
        before = counts_before.get(record.pattern, 0)
        current = counts_now.get(record.pattern, 0)
        fixed = recent.get(record.pattern, 0) == 0 and (
            record.status == "fixed"
            or _aware(record.last_seen) < now - timedelta(days=FIXED_AFTER_DAYS)
        )
        mistakes.append(
            MistakeTrend(record.pattern, before, current, _trend(before, current), fixed)
        )

    rate_now = _rate(store.admin_speech_totals(row.user_id, now - week, now + timedelta(seconds=1)))
    rate_before = _rate(store.admin_speech_totals(row.user_id, now - 2 * week, now - week))
    speech = RatePair(
        rate_before,
        rate_now,
        _trend(rate_before, rate_now) if rate_before is not None and rate_now is not None else None,
    )
    return PersonDetail(
        row=row,
        practised_today=row.last_practice == today,
        bars=bars,
        mistakes=mistakes,
        speech=speech,
        feedback=store.admin_feedback_of(row.user_id, FEEDBACK_ROWS),
        consent_at=consent_at,
    )
