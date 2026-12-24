"""View models for the admin People pages (issues #232 to #234, Arjun's spec v2).

Turns the numbers from `people.py` into the plain strings and sizes the templates print.
Only numbers, dates, chip words and mistake type names get here; the one free text is the
feedback a person sent on purpose.
"""

from datetime import UTC, date, datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from . import cost
from .config import Settings
from .patterns import label
from .people import (
    FULL_BAR_MINUTES,
    PersonDetail,
    PersonRow,
    Trend,
    build_people,
    build_person,
    fetch,
    sort_rows,
)
from .stats import local_day
from .store import FeedbackRecord, Store

TEXT_LIMIT = 600
RANGES = (14, 30)
FACES = {1: "Hard", 2: "Hard", 3: "Okay", 4: "Great", 5: "Great"}
KINDS = {"bug": "Bug", "idea": "Idea", "tutor": "Tutor reply", "other": "Other"}
TREND_WORDS: dict[str, tuple[str, str, str]] = {
    "fewer": ("↓", "Fewer", "good"),
    "same": ("→", "Same", ""),
    "more": ("↑", "More", "bad"),
}


def money(value: float | None) -> str:
    return "–" if value is None else f"${value:.2f}"


def short_date(day: date) -> str:
    return f"{day.day} {day:%b}"


def when(day: date | None, today: date) -> str:
    if day is None:
        return "Not started"
    gap = (today - day).days
    if gap <= 0:
        return "Today"
    return "Yesterday" if gap == 1 else f"{gap} days ago"


def _height(minutes: float) -> int:
    """Percent of the bar box: 20 minutes fills it, any practice shows at least a sliver."""
    if minutes <= 0:
        return 0
    return max(8, min(100, round(minutes / FULL_BAR_MINUTES * 100)))


def _row_view(row: PersonRow, today: date, days: int) -> dict[str, Any]:
    failed_bad = any(c.kind == "failing" for c in row.chips)
    return {
        "id": row.user_id,
        "name": row.name,
        "disabled": row.disabled,
        "last": when(row.last_practice, today),
        "chips": [{"kind": c.kind, "text": c.text} for c in row.chips],
        "bars": [
            {"h": _height(m), "today": i == len(row.bars) - 1} for i, m in enumerate(row.bars)
        ],
        "days": row.days_practised,
        "range": days,
        "minutes": row.minutes,
        "streak": row.streak,
        "failed": "–" if row.failed_percent is None else f"{round(row.failed_percent)}%",
        "failed_bad": failed_bad,
        "speed": "–" if row.p95_ms is None else f"{row.p95_ms / 1000:.1f} s",
        "cost": money(row.cost_usd),
    }


def prices(settings: Settings) -> cost.Prices:
    return cost.Prices(
        settings.claude_price_input,
        settings.claude_price_cache_read,
        settings.claude_price_cache_write,
        settings.claude_price_output,
    )


def window_start(today: date, days: int, tz: ZoneInfo) -> datetime:
    first = today - timedelta(days=days - 1)
    return datetime(first.year, first.month, first.day, tzinfo=tz).astimezone(UTC)


def people_context(
    store: Store, settings: Settings, now: datetime, days: int, show: str, order: str
) -> dict[str, Any]:
    tz = settings.timezone
    today = local_day(now, tz)
    data = fetch(store, settings, window_start(today, days, tz), window_start(today, 1, tz))
    rows = build_people(data, settings, now, days, prices(settings))
    looking = [r for r in rows if r.chips]
    practised_week = sum(
        1 for r in rows if r.last_practice is not None and (today - r.last_practice).days < 7
    )
    costs = [r.cost_usd for r in rows if r.cost_usd is not None]
    if show == "look":
        shown = sort_rows(looking, "last")
    else:
        shown = sort_rows(rows, order if order in ("look", "last", "cost") else "look")  # type: ignore[arg-type]
    return {
        "people": [_row_view(r, today, days) for r in shown],
        "total": len(rows),
        "look": len(looking),
        "practised_week": practised_week,
        "cost": money(sum(costs)) if costs else "–",
        "has_cost": bool(costs),
    }


def _feedback_view(item: FeedbackRecord, tz: ZoneInfo) -> dict[str, Any]:
    moment = item.created_at if item.created_at.tzinfo else item.created_at.replace(tzinfo=tz)
    word = FACES.get(item.rating or 0)
    return {
        "face": word,
        "rating": f"{item.rating} of 5" if item.rating else None,
        "topics": ", ".join(t.capitalize() for t in item.topics),
        "kind": KINDS.get(item.kind, item.kind),
        "date": short_date(local_day(moment, tz)),
        "text": (item.text or "")[:TEXT_LIMIT],
    }


STEP_WORDS = {
    "topic": "Topic",
    "roleplay": "Role-play",
    "mistake_practice": "Fix a mistake",
    "words": "Three words",
    "free_chat": "Free talk",
    "tone": "Wording tip",
}
AREA_WORDS = {"grammar": "Grammar", "words": "Words", "situations": "Situations"}


def plan_view(
    store: Store, user_id: int, tz: ZoneInfo, today: date, last_practice: date | None
) -> dict[str, Any]:
    """What Lily plans for one person: the kind of each step, never its title or topic (those
    can hold the learner's own words), and the rule's own sentence for why."""
    plan, updated = store.for_user(user_id).get_plan()
    priority = plan.priority or {}
    area = priority.get("area")
    when_changed = "No plan yet"
    if updated is not None:
        moment = updated if updated.tzinfo else updated.replace(tzinfo=UTC)
        local = moment.astimezone(tz)
        stamp = local.strftime("%H:%M")
        when_changed = (
            f"Today {stamp}" if local.date() == today else f"{short_date(local.date())} {stamp}"
        )
    reason = priority.get("reason")
    return {
        "area": AREA_WORDS.get(area if isinstance(area, str) else "", "Not decided yet"),
        "area_chosen": plan.focus_pinned,
        "steps": [
            {
                "kind": STEP_WORDS.get(step.kind, "Other"),
                "chosen": step.pinned,
            }
            for step in plan.steps
        ],
        "reason": reason if isinstance(reason, str) else None,
        "changed": when_changed,
        "days_since": None if last_practice is None else max(0, (today - last_practice).days),
    }


def _trend_view(trend: Trend | None) -> dict[str, str] | None:
    if trend is None:
        return None
    arrow, word, tone = TREND_WORDS[trend]
    return {"arrow": arrow, "word": word, "tone": tone}


def person_context(
    store: Store, settings: Settings, now: datetime, days: int, user_id: int
) -> dict[str, Any] | None:
    """The detail page of one person, or None for an id that does not exist."""
    tz = settings.timezone
    today = local_day(now, tz)
    data = fetch(store, settings, window_start(today, days, tz), window_start(today, 1, tz))
    rows = build_people(data, settings, now, days, prices(settings))
    row = next((r for r in rows if r.user_id == user_id), None)
    account = next((a for a in data.accounts if a.id == user_id), None)
    if row is None or account is None:
        return None
    detail: PersonDetail = build_person(
        store, settings, row, data.sessions, now, account.consent_at
    )
    top_bar = max((m for _, m in detail.bars), default=0)
    scale = max((max(m.before, m.now) for m in detail.mistakes), default=0)
    seen = row.last_seen
    if seen is None:
        seen_text = "never seen"
    else:
        aware = seen if seen.tzinfo else seen.replace(tzinfo=tz)
        local = aware.astimezone(tz)
        stamp = local.strftime("%H:%M")
        seen_text = (
            f"seen today {stamp}"
            if local.date() == today
            else f"seen {short_date(local.date())} {stamp}"
        )
    consent = (
        "Not accepted"
        if row.consent_version is None
        else "Owner, not asked"
        if row.consent_version == 0
        else f"Version {row.consent_version}, accepted "
        + (short_date(local_day(detail.consent_at, tz)) if detail.consent_at else "earlier")
    )
    practised = "Practised today" if detail.practised_today else when(row.last_practice, today)
    return {
        "id": user_id,
        "name": row.name,
        "disabled": row.disabled,
        "limit_now": "usual limit" if account.daily_limit is None else str(account.daily_limit),
        "status": f"{practised} · joined {short_date(row.joined)}",
        "days_text": f"{row.days_practised} of {days}",
        "range": days,
        "minutes": row.minutes,
        "streak": row.streak,
        "cost": money(row.cost_usd),
        "chips": [{"kind": c.kind, "text": c.text} for c in row.chips],
        "bars": [
            {
                "date": short_date(day),
                "minutes": m,
                "h": max(4, round(m / top_bar * 100)) if top_bar and m > 0 else 0,
                "today": day == today,
            }
            for day, m in detail.bars
        ],
        "first_label": short_date(detail.bars[0][0]) if detail.bars else "",
        "mistakes": [
            {
                "name": label(m.pattern),
                "before": m.before,
                "now": m.now,
                "before_h": round(m.before / scale * 100) if scale else 0,
                "now_h": round(m.now / scale * 100) if scale else 0,
                "fixed": m.fixed,
                "trend": _trend_view(m.trend),
            }
            for m in detail.mistakes
        ],
        "speech": {
            "before": detail.speech.before,
            "now": detail.speech.now,
            "trend": _trend_view(detail.speech.trend),
        },
        "failed_text": (
            "No turns yet"
            if not row.turns
            else f"{row.failed} of {row.turns} ({round(row.failed_percent or 0)}%)"
        ),
        "p95": "–" if row.p95_ms is None else f"{row.p95_ms / 1000:.1f} s",
        "limit_text": (
            f"{row.today_turns} of {row.daily_limit} turns"
            if row.daily_limit
            else f"{row.today_turns} turns, no limit"
        ),
        "feedback": [_feedback_view(f, tz) for f in detail.feedback],
        "phones": f"{row.phones}, {seen_text}",
        "consent": consent,
        "joined": short_date(row.joined),
        "plan": plan_view(store, user_id, tz, today, row.last_practice),
    }
