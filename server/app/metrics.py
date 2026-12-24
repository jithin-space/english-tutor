"""Per-turn performance metrics: where each turn's time went, tokens, and errors.

Nothing here stores learner text. A `TurnRecorder` follows one turn through the route; saving
it must never fail or slow the turn, so `save` swallows and logs every error. `summarize`
turns stored samples into the numbers behind GET /metrics/performance.
"""

import logging
import math
import statistics
import time
from collections import Counter, defaultdict
from collections.abc import Iterator
from contextlib import contextmanager
from contextvars import ContextVar
from dataclasses import dataclass, field
from datetime import UTC, date, datetime, timedelta
from typing import TYPE_CHECKING, Literal
from zoneinfo import ZoneInfo

from .schemas import (
    DayPerformance,
    PerformanceOut,
    PerformanceWindow,
    SessionPerformance,
    Spread,
    TokenAverages,
    UserPerformance,
)

if TYPE_CHECKING:
    from .store import Store

log = logging.getLogger("english_tutor")

Stage = Literal["upload", "stt", "tutor", "tts"]
STAGES = (
    "upload_ms",
    "stt_ms",
    "tutor_ms",
    "tts_ms",
    "first_audio_ms",
    "first_sentence_ms",
    "first_sentence_tts_ms",
    "first_sound_ms",
)
SLOWEST_SESSIONS = 20
MAX_HEADER_LENGTH = 32


@dataclass(frozen=True)
class TokenUsage:
    model: str
    input_tokens: int
    cache_read_tokens: int
    cache_write_tokens: int
    output_tokens: int
    call: str = "turn"  # turn, greeting, summary or practice
    ms: int | None = None


_usage: ContextVar[list[TokenUsage] | None] = ContextVar("turn_token_usage", default=None)


@contextmanager
def usage_scope() -> Iterator[list[TokenUsage]]:
    """Collects the Claude usage reported by any call made inside the block."""
    used: list[TokenUsage] = []
    token = _usage.set(used)
    try:
        yield used
    finally:
        _usage.reset(token)


def report_usage(usage: TokenUsage) -> None:
    """Called by the tutor after each Claude call; does nothing outside a usage scope."""
    used = _usage.get()
    if used is not None:
        used.append(usage)


def clean_header(value: str | None) -> str | None:
    """Client info is untrusted text: keep it short and plain before it is stored."""
    if not value:
        return None
    cleaned = "".join(c for c in value.strip()[:MAX_HEADER_LENGTH] if c.isprintable())
    return cleaned or None


def ms_since(start: float, end: float | None = None) -> int:
    return round(((time.monotonic() if end is None else end) - start) * 1000)


@dataclass
class TurnRecorder:
    session_id: str
    input_kind: Literal["audio", "text"] = "text"
    streamed: bool = False
    app_version: str | None = None
    network: str | None = None
    stage: Stage = "upload"
    upload_bytes: int | None = None
    upload_ms: int | None = None
    stt_ms: int | None = None
    tutor_ms: int | None = None
    tts_ms: int | None = None
    first_audio_ms: int | None = None
    first_sentence_ms: int | None = None
    first_sentence_tts_ms: int | None = None
    total_ms: int | None = None
    turn_id: int | None = None
    error_stage: Stage | None = None
    error_code: int | None = None
    error_name: str | None = None  # the stable code the app sees, e.g. tutor_timeout
    usage: list[TokenUsage] = field(default_factory=list)
    saved: bool = False

    def fail(self, code: int | None, stage: Stage | None = None, name: str | None = None) -> None:
        self.error_stage = stage or self.stage
        self.error_code = code
        self.error_name = name

    def save(self, store: "Store") -> None:
        """Stores the metric once. Never raises: a metric is not worth failing a turn."""
        if self.saved:
            return
        self.saved = True
        try:
            store.add_turn_metric(self)
        except Exception:
            log.exception("Could not save turn metrics")


@dataclass(frozen=True)
class Sample:
    """One stored turn, as `summarize` reads it."""

    created_at: datetime
    session_id: str
    upload_bytes: int | None
    upload_ms: int | None
    stt_ms: int | None
    tutor_ms: int | None
    tts_ms: int | None
    first_audio_ms: int | None
    first_sound_ms: int | None
    total_ms: int | None
    input_tokens: int | None
    cache_read_tokens: int | None
    output_tokens: int | None
    error_stage: str | None
    error_name: str | None
    app_version: str | None
    network: str | None
    user_id: int = 0
    first_sentence_ms: int | None = None
    first_sentence_tts_ms: int | None = None

    @property
    def failed(self) -> bool:
        return self.error_stage is not None


def percentile(values: list[int], fraction: float) -> int | None:
    """Nearest-rank percentile: with few turns, p95 is simply the slowest."""
    if not values:
        return None
    ordered = sorted(values)
    return ordered[max(math.ceil(fraction * len(ordered)) - 1, 0)]


def spread(values: list[int]) -> Spread:
    median = round(statistics.median(values)) if values else None
    return Spread(n=len(values), median_ms=median, p95_ms=percentile(values, 0.95))


def _present(samples: list[Sample], name: str) -> list[int]:
    return [v for s in samples if (v := getattr(s, name)) is not None]


def _local_day(moment: datetime, tz: ZoneInfo) -> date:
    aware = moment if moment.tzinfo else moment.replace(tzinfo=UTC)
    return aware.astimezone(tz).date()


def _average(values: list[int]) -> float | None:
    return round(sum(values) / len(values), 1) if values else None


def _window(samples: list[Sample], days: int, today: date, tz: ZoneInfo) -> PerformanceWindow:
    first = today - timedelta(days=days - 1)
    inside = [s for s in samples if _local_day(s.created_at, tz) >= first]
    ok = [s for s in inside if not s.failed]
    by_day: dict[date, list[Sample]] = defaultdict(list)
    for sample in inside:
        by_day[_local_day(sample.created_at, tz)].append(sample)
    per_day = []
    for day in sorted(by_day):
        totals = _present([s for s in by_day[day] if not s.failed], "total_ms")
        per_day.append(
            DayPerformance(
                date=day,
                turns=len(by_day[day]),
                errors=sum(s.failed for s in by_day[day]),
                total=spread(totals),
            )
        )
    return PerformanceWindow(
        days=days,
        turns=len(inside),
        errors=len(inside) - len(ok),
        error_rate=round((len(inside) - len(ok)) / len(inside), 3) if inside else None,
        errors_by_name=dict(
            sorted(
                Counter(
                    s.error_name or s.error_stage or "unknown" for s in inside if s.failed
                ).items()
            )
        ),
        total=spread(_present(ok, "total_ms")),
        stages={name: spread(_present(ok, name)) for name in STAGES},
        tokens=TokenAverages(
            input=_average(_present(ok, "input_tokens")),
            cache_read=_average(_present(ok, "cache_read_tokens")),
            output=_average(_present(ok, "output_tokens")),
        ),
        average_upload_bytes=_average(_present(ok, "upload_bytes")),
        per_day=per_day,
    )


def _sessions(samples: list[Sample]) -> list[SessionPerformance]:
    grouped: dict[str, list[Sample]] = defaultdict(list)
    for sample in samples:
        grouped[sample.session_id].append(sample)
    rows = []
    for session_id, items in grouped.items():
        ok = [s for s in items if not s.failed]
        last = max(items, key=lambda s: s.created_at)
        rows.append(
            SessionPerformance(
                session_id=session_id,
                started_at=min(s.created_at for s in items),
                turns=len(items),
                errors=len(items) - len(ok),
                total=spread(_present(ok, "total_ms")),
                upload=spread(_present(ok, "upload_ms")),
                app_version=last.app_version,
                network=last.network,
            )
        )
    # Slowest first, so a bad-network session stands out; sessions with no timing go last.
    rows.sort(key=lambda r: -(r.total.p95_ms or -1))
    return rows[:SLOWEST_SESSIONS]


def _users(samples: list[Sample]) -> list[UserPerformance]:
    grouped: dict[int, list[Sample]] = defaultdict(list)
    for sample in samples:
        grouped[sample.user_id].append(sample)
    rows = [
        UserPerformance(
            user_id=user_id,
            turns=len(items),
            errors=sum(s.failed for s in items),
            total=spread(_present([s for s in items if not s.failed], "total_ms")),
        )
        for user_id, items in grouped.items()
    ]
    rows.sort(key=lambda r: -(r.total.p95_ms or -1))
    return rows


def summarize(samples: list[Sample], now: datetime, tz: ZoneInfo) -> PerformanceOut:
    """`samples` are the last 30 days (or fewer); the 7-day window is cut from them."""
    today = now.astimezone(tz).date()
    return PerformanceOut(
        generated_at=now,
        windows=[_window(samples, 7, today, tz), _window(samples, 30, today, tz)],
        sessions=_sessions(samples),
        users=_users(samples),
    )
