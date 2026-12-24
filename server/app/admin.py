"""The read-only /admin dashboard for the maintainer (issue #103).

Off unless ADMIN_ENABLED is set; then it is a small server-rendered site behind a login form.
The token goes in the form body and is compared in constant time. A successful login sets a
signed cookie that holds no token, only a session id and an expiry. The valid ids live in
memory, so Sign out really ends the session (a restart signs everyone out). Learner
conversation text is never read here.
"""

import asyncio
import hashlib
import hmac
import logging
import secrets
import sys
import time
from collections import Counter, defaultdict, deque
from collections.abc import Callable
from datetime import UTC, date, datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from fastapi import APIRouter, Form, Request
from fastapi.responses import HTMLResponse, RedirectResponse, Response

from . import admin_actions, admin_invite, cost
from .admin_pages import render
from .admin_people import RANGES, people_context, person_context
from .config import Settings
from .metrics import percentile
from .stats import local_day
from .store import Store
from .weeks import Weeks, build_weeks, csv_text

log = logging.getLogger("english_tutor")

SESSION_HOURS = 12
COOKIE = "admin_session"
FAILED_LOGIN_CAP = 20  # failed logins in the window, whatever the address
FAILED_LOGIN_WINDOW = 600.0
WRONG_TOKEN_DELAY = 1.0
SLOW_P90_MS = 6000
ROWS = 20
MORE_ROWS = 100
FEEDBACK_ROWS = 10
TEXT_LIMIT = 600
SECURITY_HEADERS = {
    "Cache-Control": "no-store",
    "X-Frame-Options": "DENY",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "Content-Security-Policy": (
        "default-src 'none'; style-src 'unsafe-inline'; img-src data:; "
        "form-action 'self'; frame-ancestors 'none'"
    ),
}
LOCAL_HOSTS = {"localhost", "127.0.0.1", "::1"}
KINDS = {"bug": "Bug", "idea": "Idea", "tutor": "Tutor reply", "other": "Other"}
NOTICES = {
    **admin_actions.DONE,
    "badlimit": "The daily limit is a number from 0 to 10000, or empty.",
}
# Stages only some turns have (early streams, or an app that reports): shown when any turn has one.
OPTIONAL_STAGES = ("first_sentence_ms", "first_sentence_tts_ms", "first_sound_ms")
STAGES = {"upload": "network", "stt": "speech to text", "tutor": "Claude", "tts": "voice"}


class AdminSessions:
    """Valid sign-ins and the failed-login cap. In memory, one server instance."""

    def __init__(self, token: str, clock: Callable[[], float] = time.time) -> None:
        # A key of its own, so the cookie signature never exposes or reuses the token itself.
        self._key = hmac.new(
            token.encode(), b"english-tutor admin cookie v1", hashlib.sha256
        ).digest()
        self._clock = clock
        self._sessions: dict[str, float] = {}
        self._failures: deque[float] = deque()

    def locked(self) -> bool:
        now = self._clock()
        while self._failures and self._failures[0] < now - FAILED_LOGIN_WINDOW:
            self._failures.popleft()
        return len(self._failures) >= FAILED_LOGIN_CAP

    def failed(self) -> None:
        self._failures.append(self._clock())

    def _sign(self, payload: str) -> str:
        return hmac.new(self._key, payload.encode(), hashlib.sha256).hexdigest()

    def start(self) -> str:
        now = self._clock()
        self._sessions = {k: v for k, v in self._sessions.items() if v > now}
        session_id = secrets.token_urlsafe(24)
        expires = now + SESSION_HOURS * 3600
        self._sessions[session_id] = expires
        payload = f"{session_id}.{int(expires)}"
        return f"{payload}.{self._sign(payload)}"

    def csrf(self, cookie: str | None) -> str:
        """The form token of a signed-in browser: it depends on its session id and the key, so
        another site cannot know it (and a form without it is refused)."""
        if not cookie:
            return ""
        return self._sign(f"csrf.{cookie.partition('.')[0]}")

    def csrf_ok(self, cookie: str | None, value: str) -> bool:
        expected = self.csrf(cookie)
        return bool(expected) and hmac.compare_digest(
            value.encode("utf-8", "replace"), expected.encode()
        )

    def valid(self, cookie: str | None) -> bool:
        if not cookie:
            return False
        session_id, _, rest = cookie.partition(".")
        expires, _, signature = rest.partition(".")
        expected = self._sign(f"{session_id}.{expires}").encode()
        if not hmac.compare_digest(signature.encode("utf-8", "replace"), expected):
            return False
        until = self._sessions.get(session_id)
        return until is not None and until > self._clock()

    def end(self, cookie: str | None) -> None:
        if cookie:
            self._sessions.pop(cookie.partition(".")[0], None)


def _seconds(ms: int | None) -> str:
    return "—" if ms is None else f"{ms / 1000:.1f} s"


def _money(value: float | None) -> str:
    return "—" if value is None else f"${value:.3f}"


def _local_time(moment: datetime, tz: ZoneInfo) -> str:
    aware = moment if moment.tzinfo else moment.replace(tzinfo=UTC)
    return aware.astimezone(tz).strftime("%d %b %H:%M")


def _window_start(today: date, days: int, tz: ZoneInfo) -> datetime:
    first = today - timedelta(days=days - 1)
    return datetime(first.year, first.month, first.day, tzinfo=tz).astimezone(UTC)


def practice_section(store: Store, settings: Settings, today: date, days: int) -> dict[str, Any]:
    tz = settings.timezone
    sessions = store.admin_practice_sessions(
        settings.practice_min_turns, _window_start(today, days, tz)
    )
    by_day: dict[date, list[Any]] = defaultdict(list)
    for s in sessions:
        by_day[local_day(s.started_at, tz)].append(s)
    rows: list[dict[str, Any]] = []
    for offset in range(days - 1, -1, -1):
        day = today - timedelta(days=offset)
        rows.append(
            {
                "date": day.isoformat(),
                "label": str(day.day),
                "today": day == today,
                "sessions": len(by_day.get(day, [])),
                "minutes": round(sum(s.minutes for s in by_day.get(day, [])), 1),
            }
        )
    top = max((r["minutes"] for r in rows), default=0)
    for r in rows:
        r["height"] = max(round(r["minutes"] / top * 80), 3) if top and r["minutes"] else 0
    return {
        "sessions": len(sessions),
        "practice_days": len(by_day),
        "minutes": round(sum(r["minutes"] for r in rows)),
        "days": rows,
    }


def metric_sections(
    store: Store, settings: Settings, now: datetime, today: date, days: int, more: bool
) -> tuple[dict[str, Any], dict[str, Any]]:
    tz = settings.timezone
    samples = store.admin_metric_samples(_window_start(today, days, tz))
    ok = [s for s in samples if not s.failed]

    def row(name: str, field: str) -> dict[str, Any]:
        values = [v for s in ok if (v := getattr(s, field)) is not None]
        p90 = percentile(values, 0.9)
        p50 = percentile(values, 0.5)
        return {
            "name": name,
            "p50": _seconds(p50),
            "p90": _seconds(p90),
            "n": len(values),
            "slow": p90 is not None and p90 > SLOW_P90_MS,
        }

    stages = [
        ("Speech to text", "stt_ms"),
        ("Claude", "tutor_ms"),
        ("Voice", "tts_ms"),
        ("Claude to first sentence", "first_sentence_ms"),
        ("Voice for first sentence", "first_sentence_tts_ms"),
        ("Time to first sound", "first_sound_ms"),
        ("Whole turn", "total_ms"),
    ]
    speed = {
        "turns": len(ok),
        "rows": [
            row(name, field)
            for name, field in stages
            if field not in OPTIONAL_STAGES or any(getattr(s, field) is not None for s in ok)
        ],
    }
    failed = sorted((s for s in samples if s.failed), key=lambda s: s.created_at, reverse=True)
    limit = MORE_ROWS if more else ROWS
    failures = {
        "count": len(failed),
        "turns": len(samples),
        "percent": round(len(failed) * 100 / len(samples), 1) if samples else 0,
        "by_stage": ", ".join(
            f"{STAGES.get(stage, stage)} {n}"
            for stage, n in sorted(Counter(s.error_stage or "unknown" for s in failed).items())
        ),
        "more": len(failed) > limit,
        "rows": [
            {
                "when": _local_time(s.created_at, tz),
                "stage": STAGES.get(s.error_stage or "", s.error_stage or "unknown"),
                "reason": (s.error_name or "failed").replace("_", " "),
            }
            for s in failed[:limit]
        ],
    }
    return speed, failures


def lily_section(store: Store, settings: Settings, today: date, days: int) -> dict[str, Any]:
    """How Lily's rules worked: counts only, overall and per person (issue 263)."""
    since = _window_start(today, days, settings.timezone)
    prices = cost.Prices(
        settings.claude_price_input,
        settings.claude_price_cache_read,
        settings.claude_price_cache_write,
        settings.claude_price_output,
    )
    calls = store.admin_claude_calls(since)
    total_offers = store.offer_counts(since)
    total_events = store.lily_event_counts(since)
    accepted = total_offers.get("accepted", 0)
    skipped = total_offers.get("declined", 0)
    people = []
    for user in store.list_users():
        offers = store.offer_counts(since, user.id)
        events = store.lily_event_counts(since, user.id)
        mine = [c for c in calls if c.user_id == user.id]
        row = {
            "name": user.display_name,
            "accepted": offers.get("accepted", 0),
            "skipped": offers.get("declined", 0),
            "dropped": events.get("step_dropped", 0),
            "changes": events.get("plan_change", 0),
            "fallbacks": events.get("plain_fallback", 0),
            "cost": _money(cost.usd(mine, prices)) if mine else "–",
        }
        if any(row[k] for k in ("accepted", "skipped", "dropped", "changes", "fallbacks")) or mine:
            people.append(row)
    answered = accepted + skipped
    return {
        "accepted": accepted,
        "skipped": skipped,
        "accepted_percent": round(accepted * 100 / answered) if answered else None,
        "dropped": total_events.get("step_dropped", 0),
        "changes": total_events.get("plan_change", 0),
        "fallbacks": total_events.get("plain_fallback", 0),
        "extended": total_events.get("extended", 0),
        "hard_stops": total_events.get("hard_stop", 0),
        "people": people,
    }


def cost_section(store: Store, settings: Settings, today: date, days: int) -> dict[str, Any]:
    tz = settings.timezone
    prices = cost.Prices(
        settings.claude_price_input,
        settings.claude_price_cache_read,
        settings.claude_price_cache_write,
        settings.claude_price_output,
    )
    records = store.admin_claude_calls(_window_start(today, days, tz))
    by_day: dict[date, list[cost.CallRecord]] = defaultdict(list)
    by_session: dict[str, list[cost.CallRecord]] = defaultdict(list)
    for r in records:
        by_day[local_day(r.created_at, tz)].append(r)
        by_session[r.session_id].append(r)
    day_rows: list[dict[str, Any]] = []
    for day in sorted(by_day, reverse=True)[:14]:
        items = by_day[day]
        day_rows.append(
            {
                "date": day.isoformat(),
                "sessions": len({r.session_id for r in items}),
                "input": sum(r.input_tokens for r in items),
                "output": sum(r.output_tokens for r in items),
                "cached": sum(r.cache_read_tokens for r in items),
                "usd": cost.usd(items, prices),
            }
        )
    top = max((d["usd"] or 0 for d in day_rows), default=0)
    for d in day_rows:
        d["bar"] = round((d["usd"] or 0) / top * 60) if top else 0
        d["cost"] = _money(d["usd"])
    recent = sorted(by_session.values(), key=lambda items: min(r.created_at for r in items))[-10:]
    total = cost.usd(records, prices)
    return {
        "sessions": len(by_session),
        "today": _money(cost.usd(by_day.get(today, []), prices)),
        "period": _money(total),
        "average": _money(round(total / len(by_session), 4))
        if total is not None and by_session
        else "—",
        "days": day_rows,
        "recent": [
            {
                "started": _local_time(min(r.created_at for r in items), tz),
                "tokens": sum(
                    r.input_tokens + r.cache_read_tokens + r.cache_write_tokens + r.output_tokens
                    for r in items
                ),
                "cost": _money(cost.usd(items, prices)),
            }
            for items in reversed(recent)
        ],
    }


def feedback_section(store: Store, settings: Settings, more: bool) -> dict[str, Any]:
    tz = settings.timezone
    limit = MORE_ROWS if more else FEEDBACK_ROWS
    found = store.admin_list_feedback(limit + 1)
    items = []
    for f in found[:limit]:
        text = f.text or ""
        meta = " · ".join(
            x for x in (f.app_version and f"App {f.app_version}", f.device_model, f.network) if x
        )
        items.append(
            {
                "rating": f.rating,
                "topics": ", ".join(f.topics),
                "kind": KINDS.get(f.kind, "Other"),
                "date": _local_time(f.created_at, tz),
                "text": text if len(text) <= TEXT_LIMIT else text[:TEXT_LIMIT] + "…",
                "meta": meta,
            }
        )
    return {"entries": items, "more": len(found) > limit}


def safe(name: str, build: Callable[[], Any]) -> Any:
    """One section failing must not take the page down."""
    try:
        return build()
    except Exception:
        log.exception("Admin section %s failed", name)
        return None


def build_router(settings: Settings, clock: Callable[[], datetime]) -> APIRouter:
    router = APIRouter(prefix="/admin")
    # ADMIN_TOKEN signs in and allows actions; without it API_TOKEN signs in and the page is
    # view-only (ADR 0008).
    login_token = settings.admin_token or settings.api_token
    sessions = AdminSessions(login_token)

    def reply(response: Response) -> Response:
        response.headers.update(SECURITY_HEADERS)
        return response

    def page(
        name: str, status_code: int = 200, request: Request | None = None, **context: object
    ) -> Response:
        csrf = sessions.csrf(request.cookies.get(COOKIE)) if request else ""
        context = {"actions": settings.admin_token is not None, **context}
        return reply(HTMLResponse(render(name, csrf=csrf, **context), status_code=status_code))

    def go(path: str) -> Response:
        return reply(RedirectResponse(path, status_code=303))

    def secure(request: Request) -> bool:
        if settings.admin_cookie_secure is not None:
            return settings.admin_cookie_secure
        return (request.url.hostname or "") not in LOCAL_HOSTS

    def signed_in(request: Request) -> bool:
        return sessions.valid(request.cookies.get(COOKIE))

    @router.get("/login")
    async def login_form(request: Request) -> Response:
        return go("/admin") if signed_in(request) else page("login", error=None)

    @router.post("/login")
    async def login(request: Request, token: str = Form(default="")) -> Response:
        if hmac.compare_digest(token.encode(), login_token.encode()):
            # The right token always gets in, so wrong tries cannot lock the admin out.
            request.app.state.store.add_audit("login")
            response = go("/admin")
            response.set_cookie(
                COOKIE,
                sessions.start(),
                max_age=SESSION_HOURS * 3600,
                path="/admin",
                httponly=True,
                samesite="lax",
                secure=secure(request),
            )
            return response
        if sessions.locked():
            log.warning("Admin login refused: too many failed attempts")
            return page("login", 429, error="Too many attempts. Try again in a few minutes.")
        sessions.failed()
        request.app.state.store.add_audit("login_failed")  # no token, no address
        log.warning("Admin login failed")  # never the attempted token
        await asyncio.sleep(WRONG_TOKEN_DELAY)
        return page("login", 401, error="That token was not accepted.")

    def csrf_failed(request: Request, value: str) -> bool:
        return not sessions.csrf_ok(request.cookies.get(COOKIE), value)

    @router.post("/logout")
    async def logout(request: Request, csrf: str = Form(default="")) -> Response:
        if signed_in(request) and csrf_failed(request, csrf):
            return page("forbidden", 403)
        if signed_in(request):
            request.app.state.store.add_audit("logout")
        sessions.end(request.cookies.get(COOKIE))
        response = go("/admin/login")
        response.delete_cookie(COOKIE, path="/admin")
        return response

    if settings.admin_token:  # pages that change things need their own sign-in (ADR 0008)
        admin_invite.register(
            router,
            settings,
            page=page,
            go=go,
            signed_in=signed_in,
            csrf_failed=csrf_failed,
            clock=clock,
        )
        admin_actions.register(
            router,
            settings,
            page=page,
            go=go,
            signed_in=signed_in,
            csrf_failed=csrf_failed,
            clock=clock,
        )

    @router.get("")
    async def dashboard(request: Request, range: str = "7", more: str = "") -> Response:
        if not signed_in(request):
            return go("/admin/login")
        days = 30 if range == "30" else 7
        store: Store = request.app.state.store
        now = clock()
        tz = settings.timezone
        today = now.astimezone(tz).date()
        both = safe(
            "speed", lambda: metric_sections(store, settings, now, today, days, more == "1")
        )
        return page(
            "dashboard",
            request=request,
            days=days,
            updated=now.astimezone(tz).strftime("%H:%M"),
            practice=safe("practice", lambda: practice_section(store, settings, today, days)),
            speed=both[0] if both else None,
            failures=both[1] if both else None,
            costs=safe("cost", lambda: cost_section(store, settings, today, days)),
            lily=safe("lily", lambda: lily_section(store, settings, today, days)),
            feedback=safe("feedback", lambda: feedback_section(store, settings, more == "1")),
        )

    def people_days(range: str) -> int:
        return 30 if range == "30" else RANGES[0]

    @router.get("/people")
    async def people(
        request: Request, range: str = "14", show: str = "all", sort: str = "look"
    ) -> Response:
        if not signed_in(request):
            return go("/admin/login")
        days = people_days(range)
        now = clock()
        shown = "look" if show == "look" else "all"
        order = sort if sort in ("look", "last", "cost") else "look"
        data = safe(
            "people",
            lambda: people_context(request.app.state.store, settings, now, days, shown, order),
        )
        return page(
            "people",
            request=request,
            days=days,
            show=shown,
            sort=order,
            data=data,
            updated=now.astimezone(settings.timezone).strftime("%H:%M"),
        )

    @router.get("/people/{user_id}")
    async def person(request: Request, user_id: str, range: str = "14", done: str = "") -> Response:
        if not signed_in(request):
            return go("/admin/login")
        days = people_days(range)
        now = clock()
        if not user_id.isdigit():
            return page("notfound", 404)
        try:
            data = person_context(request.app.state.store, settings, now, days, int(user_id))
        except Exception:
            log.exception("Admin person page failed")
            return page("person", request=request, data=None, days=days)
        if data is None:
            return page("notfound", 404)
        return page(
            "person",
            request=request,
            data=data,
            days=days,
            notice=NOTICES.get(done),
            error_notice=done == "badlimit",
        )

    def weeks_data(request: Request) -> Weeks:
        store: Store = request.app.state.store
        today = clock().astimezone(settings.timezone).date()
        return build_weeks(
            store.admin_people_accounts(),
            store.admin_people_sessions(settings.practice_min_turns),
            today,
            settings.timezone,
        )

    @router.get("/weeks")
    async def weeks(request: Request) -> Response:
        if not signed_in(request):
            return go("/admin/login")
        try:
            data = weeks_data(request)
        except Exception:
            log.exception("Admin weeks page failed")
            return page("weeks", request=request, data=None)
        top_new = max((r.new_people for r in data.rows), default=0)
        top_active = max((r.active_people for r in data.rows), default=0)
        rows = [
            {
                "start": f"{r.start.day} {r.start:%b}",
                "new": r.new_people,
                "new_h": round(r.new_people / top_new * 100) if top_new else 0,
                "active": r.active_people,
                "active_h": round(r.active_people / top_active * 100) if top_active else 0,
                "back": ["–" if v is None else f"{v}%" for v in r.returned],
                "people": r.new_people,
            }
            for r in data.rows
        ]
        return page(
            "weeks",
            request=request,
            data={
                "rows": rows,
                "back": "–" if data.back_after_7 is None else f"{data.back_after_7}%",
                "eligible": data.eligible,
            },
        )

    @router.get("/weeks.csv")
    async def weeks_csv(request: Request) -> Response:
        if not signed_in(request):
            return go("/admin/login")
        return reply(
            Response(
                csv_text(weeks_data(request)),
                media_type="text/csv",
                headers={
                    "Content-Disposition": 'attachment; filename="lilibo-weeks.csv"',
                    "X-Content-Type-Options": "nosniff",
                },
            )
        )

    return router


if __name__ == "__main__":  # python -m app.admin invite|list|disable|make-admin|usage
    from .admin_cli import main

    raise SystemExit(main(sys.argv[1:]))
