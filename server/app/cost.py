"""Claude cost per session and per call type, from the tokens saved for every call.

Prices come from settings (USD per million tokens, for the configured CLAUDE_MODEL), never
from code, so a price change or a model change is an .env edit. No learner text is involved.
"""

from collections import defaultdict
from dataclasses import dataclass
from datetime import datetime

from .schemas import CostBucket, CostOut, CostSession

SESSIONS_SHOWN = 20


@dataclass(frozen=True)
class Prices:
    """USD per million tokens. Any missing price makes the estimate unavailable (None)."""

    input: float | None
    cache_read: float | None
    cache_write: float | None
    output: float | None

    @property
    def complete(self) -> bool:
        return None not in (self.input, self.cache_read, self.cache_write, self.output)


@dataclass(frozen=True)
class CallRecord:
    created_at: datetime
    session_id: str
    call: str
    input_tokens: int
    cache_read_tokens: int
    cache_write_tokens: int
    output_tokens: int
    model: str = ""
    user_id: int = 0


def usd(records: list[CallRecord], prices: Prices) -> float | None:
    if not prices.complete:
        return None
    assert prices.input is not None and prices.cache_read is not None
    assert prices.cache_write is not None and prices.output is not None
    # Anthropic reports input_tokens as the uncached part, so the four counts never overlap.
    total = (
        sum(r.input_tokens for r in records) * prices.input
        + sum(r.cache_read_tokens for r in records) * prices.cache_read
        + sum(r.cache_write_tokens for r in records) * prices.cache_write
        + sum(r.output_tokens for r in records) * prices.output
    ) / 1_000_000
    return round(total, 4)


def bucket(records: list[CallRecord], prices: Prices) -> CostBucket:
    return CostBucket(
        calls=len(records),
        input_tokens=sum(r.input_tokens for r in records),
        cache_read_tokens=sum(r.cache_read_tokens for r in records),
        cache_write_tokens=sum(r.cache_write_tokens for r in records),
        output_tokens=sum(r.output_tokens for r in records),
        usd=usd(records, prices),
    )


def by_call(records: list[CallRecord], prices: Prices) -> dict[str, CostBucket]:
    grouped: dict[str, list[CallRecord]] = defaultdict(list)
    for record in records:
        grouped[record.call].append(record)
    return {call: bucket(items, prices) for call, items in sorted(grouped.items())}


def session_cost(session_id: str, records: list[CallRecord], prices: Prices) -> CostSession:
    return CostSession(
        session_id=session_id,
        started_at=min(r.created_at for r in records),
        total=bucket(records, prices),
        by_call=by_call(records, prices),
    )


def summarize(records: list[CallRecord], prices: Prices, model: str, days: int) -> CostOut:
    grouped: dict[str, list[CallRecord]] = defaultdict(list)
    for record in records:
        grouped[record.session_id].append(record)
    sessions = sorted(
        (session_cost(sid, items, prices) for sid, items in grouped.items()),
        key=lambda s: s.started_at,
        reverse=True,
    )
    total = bucket(records, prices)
    # A session that was started but never ended (a greeting only) would drag the average
    # down, so the average is over sessions that reached their summary.
    ended = [s for s in sessions if "summary" in s.by_call]
    ended_usd = [s.total.usd for s in ended if s.total.usd is not None]
    average = (
        round(sum(ended_usd) / len(ended_usd), 4)
        if ended and len(ended_usd) == len(ended)
        else None
    )
    return CostOut(
        model=model,
        days=days,
        prices_set=prices.complete,
        sessions_counted=len(sessions),
        ended_sessions_counted=len(ended),
        models=sorted({r.model for r in records if r.model}),
        total=total,
        average_usd_per_session=average,
        by_call=by_call(records, prices),
        by_user={
            str(uid): bucket([r for r in records if r.user_id == uid], prices)
            for uid in sorted({r.user_id for r in records})
        },
        sessions=sessions[:SESSIONS_SHOWN],
    )
