"""HTTP API for Lilibo: one spoken turn at a time."""

import asyncio
import base64
import json
import logging
import shutil
import time
from collections.abc import AsyncIterator, Callable, Iterator
from contextlib import asynccontextmanager, contextmanager
from dataclasses import asdict, dataclass
from datetime import UTC, datetime, timedelta
from pathlib import Path
from typing import Any
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import Depends, FastAPI, Form, HTTPException, Query, Request, UploadFile, status
from fastapi.responses import JSONResponse, Response, StreamingResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from starlette.types import ASGIApp, Receive, Scope, Send

from . import (
    admin,
    auth,
    backup,
    cost,
    guide,
    join,
    keeps,
    metrics,
    names,
    situations,
    spoken,
    streaming,
    suggest,
    tone,
    topics,
    turns,
    words,
)
from .ack import Acknowledger
from .config import Settings, get_settings
from .db import OWNER_ID, utcnow
from .limits import MAX_AUDIO_BYTES, RequestGuard, client_ip, parse_networks
from .opening import (
    ACTIONS,
    Offer,
    Opening,
    accepted_context,
    compute_opening,
    continue_context,
    default_question,
    find_step_offer,
    greeting_context,
)
from .profile import Profile
from .progress import compute_progress, pick_focus
from .schemas import (
    AppFeedbackIn,
    ConsentGuideIn,
    ConsentIn,
    ConversationDetailOut,
    ConversationListOut,
    ConversationMessageOut,
    ConversationOut,
    CostOut,
    ExtendOut,
    FactOut,
    FeedbackAck,
    FeedbackListOut,
    FeedbackOut,
    FeedbackSessionStats,
    FirstSoundIn,
    FocusOutWrapper,
    IdeaOut,
    KeepOut,
    KeepsOut,
    MarkReadIn,
    MarkReadOut,
    NameSpeakIn,
    NameSpeakOut,
    OpeningOut,
    PerformanceOut,
    PlanOut,
    PlanStepOut,
    ProfileIn,
    ProfileOut,
    RedeemIn,
    RedeemOut,
    SessionEndOut,
    SessionFeedbackIn,
    SessionIn,
    SessionOut,
    SessionReview,
    SessionSummary,
    SituationListOut,
    SituationOut,
    SpeakIn,
    SpeakOut,
    StatsOut,
    SuggestionOut,
    SummaryOut,
    ToneTipOut,
    TopicIn,
    TopicOut,
    TurnOut,
    WelcomeIn,
    WhoSeesOut,
    WordOut,
    WordsOut,
    validate_person_name,
)
from .stats import compute_stats
from .store import ACTIVITY_MIN_LEARNER_TURNS, Conversation, FeedbackRecord, Store
from .stt import FasterWhisperTranscriber, Transcriber
from .tts import KokoroSpeaker, Speaker
from .tutor import ClaudeTutor, Tutor, TutorRefused, TutorUnavailable

log = logging.getLogger("english_tutor")

# "Another topic" makes a Claude call, so a session may change its topic this often.
MAX_TOPIC_CHANGES = 10
TOPIC_SWITCH = "Sure, let's talk about {topic}. What would you like to say about it?"
HARD_STOP_TIMES = 3  # turns stop at this many times the chosen length
EXTENSION_MINUTES = 5  # "Keep going: 5 more minutes", once per session
SUMMARY_STUCK_AFTER = timedelta(minutes=3)  # a summary pending this long failed with a restart
SPEAK_LINES_PER_DAY = 150  # lines of Lily read aloud outside a talk (Home, Summary, Progress)
NAME_CHECKS_PER_DAY = 20  # "How do you say it?" tries a person gets each day
TOPIC_GREETING = "Hi, I'm {name}! Let's talk about {topic}. What would you like to say about it?"
GREETING = "Hi, I'm {name}! It's good to hear from you. What's been happening in your day so far?"


# What the learner reads for each reason the tutor (Claude) was unavailable. No log hints.
UNAVAILABLE_DETAIL = {
    "tutor_timeout": "The tutor took too long to answer. Please try again.",
    "tutor_unreachable": "The server could not reach the tutor service. Please try again.",
    "tutor_busy": "The tutor is busy right now. Please try again in a minute.",
    "server_misconfigured": "The tutor service is not set up correctly. Ask whoever runs it.",
    "tutor_unavailable": "The tutor is unavailable. Try again.",
}


class TurnError(HTTPException):
    """An HTTP error with a stable `code` the app can turn into a clear message, so it can
    say which part failed (the recording, speech recognition or the tutor)."""

    def __init__(self, status_code: int, code: str, detail: str) -> None:
        super().__init__(status_code, detail)
        self.code = code


async def turn_error_handler(_request: Request, exc: Exception) -> JSONResponse:
    assert isinstance(exc, TurnError)
    return JSONResponse(
        {"detail": exc.detail, "code": exc.code}, status_code=exc.status_code, headers=exc.headers
    )


class ReceivedAtMiddleware:
    """Notes when a request reached the app, so a turn can tell how long its upload took:
    the route only runs once the whole body has arrived."""

    def __init__(self, app: ASGIApp) -> None:
        self.app = app

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] == "http":
            scope.setdefault("state", {})["received_at"] = time.monotonic()
        await self.app(scope, receive, send)


PRUNE_EVERY_SECONDS = 24 * 60 * 60


async def prune_metrics_daily(
    store: Store,
    days: int,
    audio_days: int = 0,
    data_dir: Path | None = None,
    audio_until_end: bool = False,
) -> None:
    """Deletes metric rows past the retention at start-up and then once a day, so a server
    that stays up for months does not keep them. A failure is logged and tried again later."""
    while True:
        try:
            await asyncio.to_thread(store.prune_metrics, days)
        except Exception:  # old metrics are harmless; never stop the server over them
            log.exception("Could not prune old metrics")
        if data_dir is not None:  # also at 0 days: it clears old recordings from before
            try:
                await asyncio.to_thread(store.prune_audio, audio_days, data_dir, audio_until_end)
            except Exception:
                log.exception("Could not delete old recordings")
        await asyncio.sleep(PRUNE_EVERY_SECONDS)


async def warm_up(transcriber: Any) -> None:
    """Loads speech-to-text in the background. The server answers while it loads; a failure is
    logged and the first turn then loads the model as before."""
    started = time.monotonic()
    try:
        await transcriber.warm_up()
        log.info("Speech-to-text ready in %.1f s", time.monotonic() - started)
    except Exception:
        log.exception("Speech-to-text warm-up failed")


def create_app(
    settings: Settings | None = None,
    *,
    transcriber: Transcriber | None = None,
    tutor: Tutor | None = None,
    speaker: Speaker | None = None,
    clock: Callable[[], datetime] | None = None,
) -> FastAPI:
    """`clock` returns the current time (aware); tests pass a fixed one."""
    settings = settings or get_settings()
    situations.configure(settings.situations_file)  # a bad file stops the start
    now = clock or (lambda: datetime.now(UTC))

    @asynccontextmanager
    async def lifespan(app: FastAPI) -> AsyncIterator[None]:
        app.state.settings = settings
        app.state.store = Store.for_data_dir(settings.data_dir)
        # API_TOKEN is the owner's token (and the admin's): the phone that works today keeps
        # working. Changing API_TOKEN replaces it.
        app.state.store.ensure_owner_token(
            auth.hash_secret(settings.api_token), settings.tutor_name
        )
        prune_task = asyncio.create_task(
            prune_metrics_daily(
                app.state.store,
                settings.metrics_retention_days,
                settings.keep_audio_days,
                settings.data_dir,
                settings.keep_audio_until_end,
            )
        )
        backup_task = (
            asyncio.create_task(backup.backup_nightly(settings, now))
            if settings.backup_key
            else None
        )
        if backup_task is None:
            log.warning("BACKUP_KEY is not set: there are no nightly backups")
        app.state.transcriber = transcriber or FasterWhisperTranscriber(
            settings.whisper_model,
            settings.whisper_device,
            settings.whisper_compute_type,
            settings.whisper_beam_size,
        )
        warm_task = (
            asyncio.create_task(warm_up(app.state.transcriber))
            if settings.whisper_warmup and hasattr(app.state.transcriber, "warm_up")
            else None
        )
        app.state.tutor = tutor or ClaudeTutor(
            settings.claude_model,
            turn_effort=settings.claude_turn_effort,
            summary_effort=settings.claude_summary_effort,
            fallbacks=settings.claude_fallbacks,
        )
        app.state.speaker = speaker or KokoroSpeaker(
            settings.tts_url, settings.tts_voice, settings.tts_speed
        )
        app.state.acknowledger = None
        ack_task = None
        if settings.early_ack:
            app.state.acknowledger = Acknowledger(app.state.speaker)
            ack_task = asyncio.create_task(app.state.acknowledger.prepare())
        yield
        prune_task.cancel()
        if ack_task is not None:
            ack_task.cancel()
        if warm_task is not None:
            warm_task.cancel()
        if backup_task is not None:
            backup_task.cancel()
        if hasattr(app.state.speaker, "aclose"):
            await app.state.speaker.aclose()

    docs = settings.enable_api_docs
    app = FastAPI(
        title="Lilibo",
        version="0.1.0",
        lifespan=lifespan,
        docs_url="/docs" if docs else None,
        redoc_url=None,
        openapi_url="/openapi.json" if docs else None,
    )
    app.add_exception_handler(TurnError, turn_error_handler)
    app.add_middleware(ReceivedAtMiddleware)
    app.add_middleware(RequestGuard)  # added last, so it runs first
    trusted_proxies = parse_networks(settings.trusted_proxies)
    app.include_router(join.build_router())
    if settings.admin_enabled:
        app.include_router(admin.build_router(settings, now))
        if not settings.admin_require_tailscale:
            log.warning(
                "ADMIN_ENABLED is on and ADMIN_REQUIRE_TAILSCALE is off: /admin answers anyone "
                "who can reach the server. Set ADMIN_REQUIRE_TAILSCALE=true before it is public."
            )
    bearer = HTTPBearer(auto_error=False)

    last_used = auth.LastUsed()
    redeem_limiter = auth.RedeemLimiter()

    def require_user(
        request: Request, creds: HTTPAuthorizationCredentials | None = Depends(bearer)
    ) -> auth.AuthUser:
        """Who is calling, from the bearer token. Sets `request.state.user` and
        `request.state.store`, a Store that sees only this person's data. Every route that is
        not public depends on this, so there is no way to reach data without a user."""
        root: Store = request.app.state.store
        info = root.token_info(auth.hash_secret(creds.credentials)) if creds else None
        if info is None:
            raise TurnError(
                status.HTTP_401_UNAUTHORIZED, "unauthorized", "Invalid or missing token"
            )
        if info.disabled:
            raise TurnError(status.HTTP_401_UNAUTHORIZED, "user_disabled", "This account is off")
        if last_used.due(info.token_id):
            root.touch_token(info.token_id, now())
        user = auth.AuthUser(info.user_id, info.is_admin, info.display_name, info.token_id)
        request.state.user = user
        request.state.store = root.for_user(user.id)
        return user

    def require_admin(user: auth.AuthUser = Depends(require_user)) -> auth.AuthUser:
        if not user.is_admin:
            raise TurnError(status.HTTP_403_FORBIDDEN, "forbidden", "Admins only")
        return user

    def require_consent(store: Store) -> None:
        """Version 0 is the owner (the app's author). Anyone else needs the current notice."""
        if not settings.require_consent:
            return
        agreed = store.consent_version()
        if agreed is None or 0 < agreed < settings.consent_version:
            raise TurnError(
                status.HTTP_403_FORBIDDEN, "consent_required", "Please accept the notice first"
            )

    def needs_consent(request: Request) -> None:
        """For routes that record, store or send a person's words: no consent, no work."""
        require_consent(request.state.store)

    def allow_turn(request: Request, session_id: str) -> None:
        """Consent and the daily limit, checked before any work is done for a turn. A retry
        of a turn that was already answered is never refused (it costs nothing)."""
        store: Store = request.state.store
        require_consent(store)
        limit = store.daily_limit(settings.user_daily_turn_limit)
        if not limit:
            return
        key = idempotency_key(request)
        if key and turns.stored_turn(store, session_id, key):
            return
        if store.completed_turns_since(start_of_today()) >= limit:
            raise daily_limit_error()

    def start_of_today(tz: ZoneInfo | None = None) -> datetime:
        tz = tz or settings.timezone
        today = now().astimezone(tz).date()
        return datetime(today.year, today.month, today.day, tzinfo=tz).astimezone(UTC)

    name_checks = names.DailyCap(NAME_CHECKS_PER_DAY)

    def daily_limit_error() -> TurnError:
        return TurnError(
            status.HTTP_429_TOO_MANY_REQUESTS,
            "daily_limit",
            "That is all for today. Come back tomorrow.",
        )

    def allow_claude_call(request: Request) -> None:
        """For the routes that make a Claude call without being a turn (a new session's greeting,
        a topic change): consent, the person's turn limit, and a hard cap on sessions per day.
        Ending a session is not checked here, so the summary of a session is never lost."""
        store: Store = request.state.store
        require_consent(store)
        start = start_of_today()
        limit = store.daily_limit(settings.user_daily_turn_limit)
        if limit and store.completed_turns_since(start) >= limit:
            raise daily_limit_error()
        cap = settings.user_daily_session_limit
        if cap and request.url.path == "/sessions" and store.sessions_started_since(start) >= cap:
            raise daily_limit_error()

    def open_session(
        request: Request, session_id: str, _user: auth.AuthUser = Depends(require_user)
    ) -> str:
        state = request.state.store.session_state(session_id)
        if state is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "session_not_found", "Session not found")
        if state == "ended":
            raise TurnError(status.HTTP_409_CONFLICT, "session_ended", "Session has ended")
        return session_id

    def within_time(request: Request, session_id: str = Depends(open_session)) -> str:
        """A turn is refused once the session has run three times the chosen length (a forgotten
        session). The app then goes to the summary page; it is not an error for the learner."""
        if request.state.store.too_long(session_id, HARD_STOP_TIMES):
            request.state.store.add_lily_event("hard_stop")
            raise TurnError(
                status.HTTP_409_CONFLICT,
                "session_too_long",
                "This talk ran well past the time. Please end it to see your summary.",
            )
        return session_id

    async def speak(request: Request, text: str) -> tuple[str | None, str | None]:
        """Returns (format, base64 audio), or (None, None) if TTS is unavailable."""
        speaker: Speaker = request.app.state.speaker
        try:
            audio = await speaker.speak(text)
        except Exception:  # the text reply is still useful without audio
            log.exception("Text-to-speech failed")
            return None, None
        return speaker.audio_format, base64.b64encode(audio).decode()

    async def opening_line(
        request: Request,
        store: Store,
        session_id: str,
        name: str,
        topic: str | None = None,
        context: str | None = None,
        question: str = "",
        fallback: str | None = None,
    ) -> str:
        """A personal greeting once the tutor knows the learner, else a friendly default.
        With a chosen topic the greeting is about it. `context` says what to offer or recap,
        and `question` is the plain version of it for when Claude cannot word it."""
        notes = store.learner_notes()
        default = GREETING.format(name=name)
        if topic:
            default = TOPIC_GREETING.format(name=name, topic=topic)
        elif not notes and not context:
            return default + question
        default = (fallback or default) + question
        try:
            with metrics.usage_scope() as used:
                try:
                    greeting: str = await request.app.state.tutor.greet(
                        notes,
                        session_id=session_id,
                        tutor_name=name,
                        topic=topic,
                        context=context,
                    )
                finally:
                    store.add_claude_calls(session_id, used)
        except (TutorRefused, TutorUnavailable) as exc:
            log.warning("Personal greeting failed, using the default: %s", exc)
            store.add_lily_event("plain_fallback")
            return default
        return greeting.strip() or default

    def known_facts_with_topic(store: Store, session_id: str) -> str:
        """The known facts, plus the topic the learner chose (quoted), for the summary."""
        facts = store.known_facts_text()
        if asks_for_polite_words(store, session_id):
            facts += (
                "\nThis talk was a role-play that asks for polite wording (work, customer or "
                "stranger): fill tone_notes."
            )
        topic = store.session_topic(session_id)
        if not topic:
            return facts
        return (
            f"{facts}\nTopic the learner chose for this session (quoted data): {json.dumps(topic)}"
        )

    def asks_for_polite_words(store: Store, session_id: str) -> bool:
        """True for a talk from a situation card that needs polite wording (work, customer,
        stranger), never for a free talk or a chat with a friend."""
        card_id = store.session_situation(session_id)
        card = situations.find(situations.current(), card_id) if card_id else None
        return card is not None and bool(set(card.tags) & tone.TONE_TAGS)

    def wording_tip_after(
        store: Store, session_id: str, review: SessionReview
    ) -> ToneTipOut | None:
        """Keeps this talk's wording notes and returns a tip when the rules say so. A failure
        here must never turn a saved summary into an error."""
        try:
            if store.get_profile().wording_tips and asks_for_polite_words(store, session_id):
                store.add_tone_notes(session_id, review.tone_notes)
            found = store.next_tone_tip(utcnow())
        except Exception:
            log.exception("Could not work out a wording tip")
            return None
        if found is None:
            return None
        info = tone.KINDS[found.kind]
        return ToneTipOut(
            kind=info.id,
            title=info.title,
            why=info.why,
            instead_of=found.example,
            example=found.better,
            note="I can only read your words, not how they sound.",
        )

    def prices() -> cost.Prices:
        return cost.Prices(
            settings.claude_price_input,
            settings.claude_price_cache_read,
            settings.claude_price_cache_write,
            settings.claude_price_output,
        )

    def log_session_cost(store: Store, session_id: str) -> None:
        """One line per finished session with what it cost. Tokens and dollars only."""
        try:
            records = store.claude_calls(datetime.min, session_id)
            total = cost.bucket(records, prices())
            log.info(
                "session_cost session=%s calls=%d input=%d cache_read=%d cache_write=%d "
                "output=%d usd=%s",
                session_id,
                total.calls,
                total.input_tokens,
                total.cache_read_tokens,
                total.cache_write_tokens,
                total.output_tokens,
                "unknown" if total.usd is None else f"{total.usd:.4f}",
            )
        except Exception:  # a report must never fail the summary
            log.exception("Could not report the session cost")

    def practice_stats(store: Store) -> StatsOut:
        tz = settings.timezone
        sessions = store.practice_sessions(settings.practice_min_turns)
        return compute_stats(sessions, now().astimezone(tz).date(), tz)

    @app.get("/stats", dependencies=[Depends(require_user)], response_model=StatsOut)
    async def stats(request: Request) -> StatsOut:
        """Daily practice streak and speaking stats, from sessions already stored."""
        store: Store = request.state.store
        tz = settings.timezone
        today = now().astimezone(tz).date()
        result = practice_stats(store)
        since = datetime(today.year, today.month, today.day, tzinfo=tz).astimezone(UTC) - timedelta(
            days=13
        )
        progress = compute_progress(
            store.practice_sessions(settings.practice_min_turns),
            store.progress_turns(since, settings.practice_min_turns),
            store.mistake_rows(),
            today,
            tz,
        )
        return result.model_copy(update={"progress": progress})

    @app.get("/focus", dependencies=[Depends(require_user)], response_model=FocusOutWrapper)
    async def focus(request: Request) -> FocusOutWrapper:
        """The skill to keep working on, for the Home card. No Claude call."""
        store: Store = request.state.store
        talks = len(store.practice_sessions(settings.practice_min_turns))
        return FocusOutWrapper(focus=pick_focus(store.mistake_rows(), talks))

    @app.get(
        "/metrics/performance", dependencies=[Depends(require_admin)], response_model=PerformanceOut
    )
    async def performance(
        request: Request, session_id: str | None = None, user_id: int | None = None
    ) -> PerformanceOut:
        """Admin only. Turns per day, median and p95 time per stage, errors and tokens for the
        last 7 and 30 days, plus the slowest sessions and a line per person.
        `?session_id=` looks at one session, `?user_id=` at one person."""
        moment = now()
        samples = request.app.state.store.admin_metric_samples(
            moment - timedelta(days=30), session_id, user_id
        )
        return metrics.summarize(samples, moment, settings.timezone)

    def learner_tz(request: Request) -> ZoneInfo:
        """The learner's time zone from the X-Timezone header; the server's setting when the
        header is missing or unknown (never an error)."""
        name = request.headers.get("x-timezone", "")
        try:
            return ZoneInfo(name) if name else settings.timezone
        except (ValueError, ZoneInfoNotFoundError):
            return settings.timezone

    def safe_opening(request: Request, store: Store) -> Opening:
        """The opening, or a plain free chat if anything about the plan goes wrong: starting
        a session must never fail because of it."""
        try:
            return compute_opening(
                store, settings.activity_cutoff_minutes, start_of_today(learner_tz(request))
            )
        except Exception:
            log.exception("Could not compute the opening")
            return Opening("free", None, None)

    def suggestion_out(offer: Offer) -> SuggestionOut:
        return SuggestionOut(
            id=offer.ref, type=offer.type, title=offer.title, why=offer.why, recap=offer.recap
        )

    @app.get(
        "/opening",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=OpeningOut,
    )
    async def get_opening(request: Request) -> OpeningOut:
        """Where Lily would start: resume first, else the next plan step, else a free chat.
        Read only: no Claude call, no session, no turn counted."""
        store: Store = request.state.store
        opening = safe_opening(request, store)
        try:
            ideas = suggest.compute_suggestions(
                store, opening, situations.current(), start_of_today(learner_tz(request))
            )
        except Exception:  # Home still works with the one suggestion
            log.exception("Could not compute the suggestions")
            ideas = []
        return OpeningOut(
            kind=opening.kind,
            suggestion=suggestion_out(opening.offer) if opening.offer else None,
            suggestions=[IdeaOut(**asdict(i)) for i in ideas],
            note=opening.note,
            actions=list(ACTIONS),
        )

    def tip_kind(kind: str) -> str:
        if kind not in tone.KINDS:
            raise TurnError(status.HTTP_404_NOT_FOUND, "tip_not_found", "No such tip")
        return kind

    @app.post("/tips/{kind}/dismiss", dependencies=[Depends(require_user)], status_code=204)
    async def dismiss_tip(request: Request, kind: str) -> None:
        """ "Not for me": the tip of this kind is not shown again."""
        request.state.store.dismiss_tone(tip_kind(kind), utcnow())

    @app.post("/tips/{kind}/practise", dependencies=[Depends(require_user)], status_code=204)
    async def practise_tip(request: Request, kind: str) -> None:
        """ "Practise this": the first step of the plan becomes a talk for this kind of tip."""
        request.state.store.add_tone_step(tip_kind(kind))

    @app.get("/plan", dependencies=[Depends(require_user)], response_model=PlanOut)
    async def get_plan(request: Request) -> PlanOut:
        """Lily's plan: this week's focus and up to 3 next steps. Read only, no Claude call."""
        store: Store = request.state.store
        plan, updated_at = store.get_plan()
        finished = [
            a.name.lower()
            for a in store.activities_since(start_of_today())
            if a.state == "finished"
        ]
        return PlanOut(
            focus_skill=plan.focus_skill,
            reason=(plan.priority or {}).get("reason"),
            steps=[
                PlanStepOut(
                    id=s.id,
                    kind=s.kind,
                    title=s.title,
                    why=s.why[:120],
                    done_today=s.title.lower() in finished,
                )
                for s in plan.steps
            ],
            change_note=plan.change_note,
            done_today=len(finished),
            updated_at=updated_at,
        )

    @app.get("/metrics/cost", dependencies=[Depends(require_admin)], response_model=CostOut)
    async def claude_cost(
        request: Request, session_id: str | None = None, user_id: int | None = None
    ) -> CostOut:
        """Admin only. What Claude calls cost: tokens and estimated USD per call type (turn,
        greeting, summary) and per session, for the last 30 days. Prices come from
        the CLAUDE_PRICE_* settings; without them only tokens are shown, and `by_user` says who
        spent it.
        `?session_id=` looks at one session, `?user_id=` at one person."""
        records = request.app.state.store.admin_claude_calls(
            now() - timedelta(days=30), session_id, user_id
        )
        return cost.summarize(records, prices(), settings.claude_model, 30)

    @app.post(
        "/sessions/{session_id}/turns/{turn_id}/first-sound",
        dependencies=[Depends(require_user)],
        status_code=status.HTTP_204_NO_CONTENT,
    )
    async def first_sound(
        request: Request, session_id: str, turn_id: int, body: FirstSoundIn
    ) -> None:
        """The app's own measure of the delay until the tutor's first sound for a turn. Send it
        after the turn's response has ended; one retry after a second is enough when the answer
        is 404 `turn_not_found` (a streamed turn's metric is saved when its stream ends). A turn
        that failed has no such value. Sending again overwrites. The app drops it on any error."""
        store: Store = request.state.store
        if store.session_state(session_id) is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "session_not_found", "Session not found")
        if not store.set_first_sound(session_id, turn_id, body.first_sound_ms, body.network):
            raise TurnError(status.HTTP_404_NOT_FOUND, "turn_not_found", "Turn not found")

    def feedback_fields(body: SessionFeedbackIn | AppFeedbackIn) -> dict[str, Any]:
        return body.model_dump(exclude={"rating"})  # the rating goes in on its own

    def feedback_out(store: Store, item: FeedbackRecord) -> FeedbackOut:
        stats = None
        if item.session_id:
            samples = store.metric_samples(datetime.min, item.session_id)
            if samples:
                done = [x.total_ms for x in samples if x.error_stage is None and x.total_ms]
                calls = store.claude_calls(datetime.min, item.session_id)
                stats = FeedbackSessionStats(
                    turns=len(samples),
                    failed_turns=sum(1 for x in samples if x.error_stage is not None),
                    average_turn_ms=round(sum(done) / len(done)) if done else None,
                    usd=cost.usd(calls, prices()) if calls else None,
                )
        return FeedbackOut(**asdict(item), session=stats)

    @app.post(
        "/sessions/{session_id}/feedback",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=FeedbackAck,
    )
    async def session_feedback(
        request: Request, session_id: str, body: SessionFeedbackIn
    ) -> FeedbackAck:
        """The learner's rating and note for a session, also after it has ended. Sending again
        replaces the first one."""
        store: Store = request.state.store
        if store.session_state(session_id) is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "session_not_found", "Session not found")
        new_id, replaced = store.save_feedback(
            session_id, rating=body.rating, **feedback_fields(body)
        )
        return FeedbackAck(id=new_id, replaced=replaced)

    @app.post(
        "/feedback",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=FeedbackAck,
    )
    async def app_feedback(request: Request, body: AppFeedbackIn) -> FeedbackAck:
        """Feedback that is not about one session (the app, a bug, an idea): a rating of 1 to 5
        and/or some text, and up to three topics."""
        new_id, _ = request.state.store.save_feedback(
            None, rating=body.rating, **feedback_fields(body)
        )
        return FeedbackAck(id=new_id)

    @app.get("/feedback", dependencies=[Depends(require_user)], response_model=FeedbackListOut)
    async def list_feedback(request: Request, unread: bool = False) -> FeedbackListOut:
        """Feedback, newest first, each with how its session went (turn time, failed turns,
        cost). `?unread=true` lists only what was not marked read. No conversation text."""
        store: Store = request.state.store
        items = [feedback_out(store, i) for i in store.list_feedback(unread)]
        return FeedbackListOut(count=len(items), feedback=items)

    @app.post(
        "/feedback/mark-read", dependencies=[Depends(require_user)], response_model=MarkReadOut
    )
    async def mark_feedback_read(request: Request, body: MarkReadIn | None = None) -> MarkReadOut:
        """Marks feedback as read: the given `ids`, or all unread items without a body."""
        ids = body.ids if body else None
        return MarkReadOut(marked=request.state.store.mark_feedback_read(ids))

    @app.post("/auth/redeem", response_model=RedeemOut)
    async def redeem_invite(request: Request, body: RedeemIn) -> RedeemOut:
        """Pairs a phone with a person: a one-time invite code in, that phone's own token out.
        Public, so it is rate limited, and a wrong code waits a moment before it answers."""
        ip = client_ip(
            request.client.host if request.client else None,
            request.headers.get("x-forwarded-for"),
            trusted_proxies,
        )
        token = auth.new_token()
        result = request.app.state.store.redeem_invite(
            auth.hash_invite_code(body.code), auth.hash_secret(token), body.device_name, now()
        )
        if result.status != "ok":
            # A right code always works; only wrong tries are capped, so nobody can lock
            # other people out of pairing by failing on purpose.
            if redeem_limiter.blocked(ip):
                raise TurnError(
                    status.HTTP_429_TOO_MANY_REQUESTS,
                    "too_many_attempts",
                    "Too many tries. Please wait a few minutes.",
                )
            redeem_limiter.failed(ip)
            await asyncio.sleep(auth.INVALID_CODE_DELAY)
            code, http = {
                "invalid": ("invite_invalid", status.HTTP_404_NOT_FOUND),
                "expired": ("invite_expired", status.HTTP_410_GONE),
                "user_disabled": ("user_disabled", status.HTTP_403_FORBIDDEN),
            }[result.status]
            raise TurnError(http, code, "That invite code does not work")
        assert result.user_id is not None and result.display_name is not None
        return RedeemOut(
            token=token,
            user_id=result.user_id,
            display_name=result.display_name,
            tutor_name=result.tutor_name,
        )

    @app.post("/auth/logout", status_code=status.HTTP_204_NO_CONTENT)
    async def logout(request: Request, user: auth.AuthUser = Depends(require_user)) -> None:
        """Ends this phone's token. Other phones of the same person keep theirs. The owner's
        API_TOKEN is shared by their devices, so logging out with it changes nothing."""
        request.app.state.store.revoke_token(user.token_id)

    @app.get("/health")
    async def health() -> dict[str, str]:
        return {"status": "ok"}

    def profile_out(user: auth.AuthUser, store: Store) -> ProfileOut:
        p = store.get_profile()
        return ProfileOut(
            user_id=user.id,
            default_tutor_name=settings.tutor_name,
            session_minutes=settings.session_length_options,
            **asdict(p),
        )

    @app.get("/me", dependencies=[Depends(require_user)], response_model=ProfileOut)
    async def get_me(request: Request) -> ProfileOut:
        return profile_out(request.state.user, request.state.store)

    @app.put(
        "/me",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=ProfileOut,
    )
    async def put_me(request: Request, body: ProfileIn) -> ProfileOut:
        """Saves what the learner says about themselves. The whole profile is replaced: a field
        left out is cleared, except display_name, which stays as it is."""
        store: Store = request.state.store
        current = store.get_profile()
        name = body.display_name or current.display_name
        if name != current.display_name:  # a name kept as it was is never refused (issue 277)
            try:
                name = validate_person_name(name)
            except ValueError as error:
                raise HTTPException(status.HTTP_422_UNPROCESSABLE_CONTENT, str(error)) from None
        tips = current.wording_tips if body.wording_tips is None else body.wording_tips
        store.save_profile(
            Profile(**{**body.model_dump(), "display_name": name, "wording_tips": tips})
        )
        return profile_out(request.state.user, store)

    @app.post("/me/name/speak", dependencies=[Depends(require_user)], response_model=NameSpeakOut)
    async def speak_name(request: Request, body: NameSpeakIn | None = None) -> NameSpeakOut:
        """Says the name aloud so the person can check it ("How do you say it?"). Only English
        letters reach the voice; the audio is not stored. Nothing goes to Claude."""
        if not name_checks.allow(request.state.user.id, start_of_today().date().isoformat()):
            raise daily_limit_error()
        p = request.state.store.get_profile()
        text = names.spoken_name(p.display_name, (body and body.name_sound) or p.name_sound)
        if text is None:
            raise TurnError(
                status.HTTP_422_UNPROCESSABLE_CONTENT,
                "name_not_speakable",
                names.SOUND_MESSAGE,
            )
        audio_format, audio_b64 = await speak(request, text)
        return NameSpeakOut(spoken=text, audio_format=audio_format, audio_base64=audio_b64)

    words.configure(settings.words_enabled, settings.timezone)

    def words_out(store: Store) -> WordsOut:
        """Today's words, or an empty answer: the screens just leave the card out."""
        try:
            given = store.todays_words()
            week_said, week_total = store.words_week()
        except Exception:
            log.exception("Could not read today's words")
            return WordsOut()
        return WordsOut(
            words=[
                WordOut(word=w.word, meaning=w.meaning, example=w.example, said=said)
                for w, said in given
            ],
            said=sum(said for _, said in given),
            total=len(given),
            week_said=week_said,
            week_total=week_total,
        )

    @app.get("/words/today", dependencies=[Depends(require_user)], response_model=WordsOut)
    async def words_today(request: Request) -> WordsOut:
        """The three words for today and which the learner has said. No Claude call."""
        return words_out(request.state.store)

    speak_lines = names.DailyCap(SPEAK_LINES_PER_DAY)

    @app.post(
        "/speak",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=SpeakOut,
    )
    async def speak_line(request: Request, body: SpeakIn) -> SpeakOut:
        """Reads one line of Lily's aloud for the screens outside a talk (Home, Summary,
        Progress, Settings). Nothing goes to Claude, nothing is stored and the text is not
        logged. Word times come with the audio when the voice can give them."""
        if not speak_lines.allow(request.state.user.id, start_of_today().date().isoformat()):
            raise daily_limit_error()
        speaker: Speaker = request.app.state.speaker
        try:
            spoken = await speaker.speak_timed(body.text)
        except Exception:
            log.exception("A line could not be read aloud")
            raise TurnError(
                status.HTTP_503_SERVICE_UNAVAILABLE, "voice_unavailable", "The voice is not ready."
            ) from None
        return SpeakOut(
            audio_format=speaker.audio_format,
            audio_base64=base64.b64encode(spoken.audio).decode(),
            words=[w.as_json() for w in spoken.words] if spoken.words else None,
        )

    guide_dir = settings.data_dir / "guide"
    consent_tries = names.DailyCap(guide.CONSENT_TRIES_PER_DAY)

    async def guide_audio(request: Request, text: str) -> Response:
        """The clip for `text`: made once, then served from disk. 503 if the voice is down."""
        speaker: Speaker = request.app.state.speaker
        voice = f"{settings.tts_voice}:{settings.tts_speed}"
        path = guide.cache_path(guide_dir, text, speaker.audio_format, voice)
        headers = {"Cache-Control": "public, max-age=86400"}
        media = "audio/mpeg" if speaker.audio_format == "mp3" else f"audio/{speaker.audio_format}"
        if path.exists():
            path.touch()  # a used clip stays among the newest, so the fixed lines are kept
            return Response(path.read_bytes(), media_type=media, headers=headers)
        try:
            audio = await speaker.speak(text)
        except Exception:
            log.exception("The spoken guide could not be made")
            raise TurnError(
                status.HTTP_503_SERVICE_UNAVAILABLE, "voice_unavailable", "The voice is not ready."
            ) from None
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(".part")
        tmp.write_bytes(audio)
        tmp.replace(path)  # a half-written file is never served
        await asyncio.to_thread(guide.trim, guide_dir)
        return Response(audio, media_type=media, headers=headers)

    @app.get("/guide/{key}")
    async def spoken_guide(request: Request, key: str) -> Response:
        """The fixed spoken line of an onboarding page, before sign-in. Public: the text is the
        same for everyone and nothing of a person is sent. Keys are in app/guide.py."""
        text = guide.LINES.get(key)
        if text is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "guide_not_found", "No such page")
        return await guide_audio(request, text)

    @app.post("/guide/consent")
    async def spoken_consent(request: Request, body: ConsentGuideIn) -> Response:
        """The consent page read aloud: the text the app shows, word for word, then a closing
        line. Public. The same text is made once; a new text counts against the address."""
        text = guide.consent_line(body.text, body.closing)
        speaker: Speaker = request.app.state.speaker
        voice = f"{settings.tts_voice}:{settings.tts_speed}"
        if not guide.cache_path(guide_dir, text, speaker.audio_format, voice).exists():
            ip = client_ip(
                request.client.host if request.client else None,
                request.headers.get("x-forwarded-for"),
                trusted_proxies,
            )
            if not consent_tries.allow(ip, start_of_today().date().isoformat()):
                raise daily_limit_error()
        return await guide_audio(request, text)

    @app.post("/me/welcome", dependencies=[Depends(require_user)], response_model=ProfileOut)
    async def finish_welcome(request: Request, body: WelcomeIn | None = None) -> ProfileOut:
        """The welcome flow is done (or skipped to the end). The first time is kept, so the
        flow does not repeat on a reinstall or a second phone. The optional body names the
        steps answered and skipped; they are logged as counts, never as answers."""
        store: Store = request.state.store
        first = store.get_profile().welcomed_at is None
        store.mark_welcomed(now())
        if first and body:
            log.info(
                "welcome_done answered=%d skipped=%d answered_steps=%s skipped_steps=%s",
                len(body.answered),
                len(body.skipped),
                ",".join(body.answered) or "none",
                ",".join(body.skipped) or "none",
            )
        return profile_out(request.state.user, store)

    @app.post("/me/consent", dependencies=[Depends(require_user)], status_code=204)
    async def give_consent(request: Request, body: ConsentIn) -> None:
        request.state.store.record_consent(body.version, now())

    @app.delete("/me/consent", dependencies=[Depends(require_user)], status_code=204)
    async def withdraw_consent(request: Request) -> None:
        """Takes consent back. Nothing is erased (DELETE /me does that); routes that process
        words answer 403 consent_required until the notice is accepted again."""
        request.state.store.withdraw_consent()

    @app.get("/me/export", dependencies=[Depends(require_user)])
    async def export_me(request: Request) -> JSONResponse:
        """Everything kept about the caller, as one JSON file."""
        return JSONResponse(
            request.state.store.export_data(),
            headers={"Content-Disposition": 'attachment; filename="lilibo-export.json"'},
        )

    @app.delete("/me", dependencies=[Depends(require_user)], status_code=204)
    async def erase_me(request: Request) -> None:
        """Deletes the caller and everything of theirs: rows, tokens and recordings."""
        user: auth.AuthUser = request.state.user
        if user.id == OWNER_ID:
            raise TurnError(
                status.HTTP_409_CONFLICT,
                "owner_cannot_be_erased",
                "The owner account cannot be erased here",
            )
        for session_id in request.state.store.erase():
            shutil.rmtree(settings.data_dir / "audio" / session_id, ignore_errors=True)

    @app.get("/me/facts", dependencies=[Depends(require_user)], response_model=list[FactOut])
    async def my_facts(request: Request) -> list[FactOut]:
        return [
            FactOut(
                key=f.key, category=f.category, fact=f.fact, updated_at=f.updated_at.isoformat()
            )
            for f in request.state.store.learner_facts()
        ]

    @app.delete("/me/facts/{key}", dependencies=[Depends(require_user)], status_code=204)
    async def forget_fact(request: Request, key: str) -> None:
        if not request.state.store.delete_fact(key):
            raise TurnError(status.HTTP_404_NOT_FOUND, "fact_not_found", "No such note")

    def conversation_out(c: Conversation) -> dict[str, Any]:
        return {
            "id": c.id,
            "title": c.title,
            "started_at": c.started_at,
            "minutes": c.minutes,
            "learner_share": c.learner_share,
            "stopped_halfway": c.stopped_halfway,
            "last_tutor_line": c.last_tutor_line,
            "situation_id": c.situation_id,
        }

    @app.get(
        "/conversations", dependencies=[Depends(require_user)], response_model=ConversationListOut
    )
    async def list_conversations(
        request: Request,
        limit: int = Query(default=20, ge=1, le=50),
        before: datetime | None = None,
    ) -> ConversationListOut:
        """Past conversations, newest first, with at least two answers from the learner. No
        text except the tutor's last line. `before` is the `next_before` of the last page."""
        items, next_before = request.state.store.list_conversations(
            settings.activity_cutoff_minutes, ACTIVITY_MIN_LEARNER_TURNS, limit, before
        )
        return ConversationListOut(
            conversations=[ConversationOut(**conversation_out(c)) for c in items],
            next_before=next_before,
        )

    @app.get(
        "/conversations/{session_id}",
        dependencies=[Depends(require_user)],
        response_model=ConversationDetailOut,
    )
    async def read_conversation(request: Request, session_id: str) -> ConversationDetailOut:
        """One past conversation with its messages. 404 if it is not the caller's, never
        finished starting, still running or deleted."""
        c = request.state.store.get_conversation(
            session_id, settings.activity_cutoff_minutes, ACTIVITY_MIN_LEARNER_TURNS
        )
        if c is None:
            raise TurnError(
                status.HTTP_404_NOT_FOUND, "conversation_not_found", "No such conversation"
            )
        return ConversationDetailOut(
            **conversation_out(c),
            messages=[
                ConversationMessageOut(role=role, text=text, at=at)
                for role, text, at in c.messages or []
            ],
        )

    @app.delete(
        "/conversations/{session_id}", dependencies=[Depends(require_user)], status_code=204
    )
    async def delete_conversation(request: Request, session_id: str) -> None:
        """Deletes the words of one conversation (404 while it is still running). Progress,
        streak, mistake counts, the plan, notes about the learner and feedback stay as they are;
        DELETE /me erases everything."""
        if not request.state.store.delete_conversation(
            session_id, settings.data_dir, settings.activity_cutoff_minutes
        ):
            raise TurnError(
                status.HTTP_404_NOT_FOUND, "conversation_not_found", "No such conversation"
            )

    @app.get("/me/keeps", dependencies=[Depends(require_user)], response_model=KeepsOut)
    async def what_we_keep() -> KeepsOut:
        """The ten kinds of data Lilibo keeps, in plain words, and who sees what: the text of
        the consent page and of Settings > What Lilibo keeps. The same for everyone;
        `{tutor}` stands for the tutor's name."""
        return KeepsOut(
            version=settings.consent_version,
            items=[KeepOut(**asdict(k)) for k in keeps.KEEPS],
            who_sees=[WhoSeesOut(title=t, text=x) for t, x in keeps.WHO_SEES],
            always=keeps.always(settings.backup_keep_days),
        )

    @app.get("/situations", dependencies=[Depends(require_user)], response_model=SituationListOut)
    async def list_situations() -> SituationListOut:
        """The situation cards for role-play practice: the same list for everyone."""
        return SituationListOut(
            situations=[
                SituationOut(**s.model_dump(exclude={"setting"})) for s in situations.current()
            ]
        )

    @app.post(
        "/sessions",
        dependencies=[Depends(require_user), Depends(allow_claude_call)],
        response_model=SessionOut,
    )
    async def start_session(request: Request, body: SessionIn | None = None) -> SessionOut:
        """Starts a session. The body is optional: {"tutor_name": "Lily"} names the tutor for
        this session, otherwise TUTOR_NAME from the settings is used."""
        store: Store = request.state.store
        name = (
            (body.tutor_name if body else None)
            or store.get_profile().tutor_name
            or settings.tutor_name
        )
        topic = body.topic if body and body.topic_mode == "free" else None
        minutes = body.minutes if body else None
        card: situations.Situation | None = None
        if body and body.situation_id:
            card = situations.find(situations.current(), body.situation_id)
            if card is None:
                raise TurnError(
                    status.HTTP_404_NOT_FOUND,
                    "situation_not_found",
                    "That situation is not in the list.",
                )
            topic = card.title  # the card wins over a topic the person typed
        if (
            body
            and body.topic_mode == "random"
            and not (body.suggestion_id or body.situation_id or body.continue_session_id)
        ):
            topic = topics.pick(
                store.recent_topics(topics.RECENT_TOPICS),
                [c.title for c in situations.current()],
            )
        opening = safe_opening(request, store)
        offer: Offer | None = None
        accepted: bool | None = None
        picked = body.suggestion_id if body else None
        earlier: Conversation | None = None
        if body and body.continue_session_id:
            earlier = store.get_conversation(
                body.continue_session_id,
                settings.activity_cutoff_minutes,
                ACTIVITY_MIN_LEARNER_TURNS,
            )
            if earlier is None:
                raise TurnError(
                    status.HTTP_404_NOT_FOUND, "conversation_not_found", "No such conversation"
                )
            card = situations.find(situations.current(), earlier.situation_id or "")
            topic = (
                card.title if card else (earlier.title if earlier.title != "Free talk" else None)
            )
        if earlier is not None:
            pass  # topic and card come from the earlier conversation; no offer is made
        elif picked and card is None and picked.startswith(suggest.CARD_PREFIX):
            # A situation card from the suggestions. A card that is gone starts a plain session.
            card = situations.find(situations.current(), picked[len(suggest.CARD_PREFIX) :])
            accepted = card is not None
            topic = card.title if card else None
        elif picked == suggest.GOAL_ID and not topic:
            goal = store.get_profile().goals
            accepted = bool(goal)
            topic = " ".join(goal.split())[:100] if goal else None
        elif body and body.suggestion_id:
            match = (
                opening.offer
                if opening.offer is not None and opening.offer.ref == body.suggestion_id
                else find_step_offer(store, body.suggestion_id)  # any step of this plan
            )
            accepted = not topic and match is not None
            if accepted:
                offer = match
        elif not topic:
            offer = opening.offer  # a plain tap on Talk: Lily makes the offer in her greeting
        if minutes is not None and minutes not in settings.session_length_options:
            raise TurnError(
                status.HTTP_422_UNPROCESSABLE_CONTENT,
                "minutes_not_allowed",
                "Choose one of: " + ", ".join(str(m) for m in settings.session_length_options),
            )
        if accepted and offer is not None:
            topic = offer.topic
        session_id = store.create_session(
            tutor_name=name,
            topic=topic,
            target_minutes=minutes,
            kind="roleplay" if card or (offer and offer.type == "roleplay") else "topic",
            offer=offer,
            offer_accepted=bool(accepted),
            situation_id=card.id if card else None,
        )
        if accepted and offer is not None and offer.type == "mistake_practice":
            store.begin_practice(session_id)  # the sentences are made at the first practice turn
        context: str | None
        if earlier is not None:
            context = continue_context(
                earlier.title, [(role, text) for role, text, _at in earlier.messages or []]
            )
            question = ""
        elif card is not None:
            context = situations.greeting_context(card)
            question = ""
        elif accepted and offer is not None:
            context = accepted_context(offer, opening.note)
            question = ""
        else:
            context = greeting_context(offer, opening.note)
            question = default_question(offer)
        if opening.note:
            store.clear_plan_note()  # told once
        greeting = await opening_line(
            request,
            store,
            session_id,
            name,
            topic,
            context=context,
            question=question,
            fallback=situations.default_greeting(card) if card else None,
        )
        store.add_turn(session_id, "tutor", greeting)  # without the name: Claude sees this again
        profile_now = store.get_profile()
        said = names.spoken_name(profile_now.display_name, profile_now.name_sound)
        shown = (
            names.written_name(profile_now.display_name) or said
        )  # the screen shows their spelling
        audio_format, audio_b64 = await speak(request, names.greet_by_name(greeting, said))
        greeting = names.greet_by_name(greeting, shown)
        return SessionOut(
            session_id=session_id,
            minutes=minutes,
            tutor_name=name,
            topic=topic,
            situation_id=card.id if card else None,
            greeting=greeting,
            suggestion_accepted=accepted,
            suggestion=None if accepted or offer is None else suggestion_out(offer),
            audio_format=audio_format,
            audio_base64=audio_b64,
        )

    @app.post(
        "/sessions/{session_id}/topic",
        dependencies=[Depends(require_user), Depends(allow_claude_call)],
        response_model=TopicOut,
    )
    async def change_topic(
        request: Request, body: TopicIn, session_id: str = Depends(open_session)
    ) -> TopicOut:
        """ "Another topic": moves a running session to a new topic. The history stays, the
        tutor says a short line moving there, and the same topic again is accepted."""
        store: Store = request.state.store
        require_consent(store)
        if not store.set_topic(session_id, body.topic, MAX_TOPIC_CHANGES):
            raise TurnError(
                status.HTTP_429_TOO_MANY_REQUESTS,
                "topic_limit",
                "That is enough topic changes for one session.",
            )
        name = store.tutor_name(session_id, settings.tutor_name)
        reply = TOPIC_SWITCH.format(topic=body.topic)
        try:
            with metrics.usage_scope() as used:
                try:
                    said: str = await request.app.state.tutor.greet(
                        store.learner_notes(),
                        session_id=session_id,
                        tutor_name=name,
                        topic=body.topic,
                        switched=True,
                    )
                finally:
                    store.add_claude_calls(session_id, used)
            reply = said.strip() or reply
        except (TutorRefused, TutorUnavailable) as exc:
            log.warning("Topic line failed, using the default: %s", exc)
        store.add_turn(session_id, "tutor", reply)
        audio_format, audio_b64 = await speak(request, reply)
        return TopicOut(
            topic=body.topic, reply=reply, audio_format=audio_format, audio_base64=audio_b64
        )

    def idempotency_key(request: Request) -> str | None:
        key = request.headers.get("idempotency-key")
        if key is None:
            return None
        if not turns.valid_idempotency_key(key):
            raise HTTPException(
                status.HTTP_422_UNPROCESSABLE_CONTENT,
                "Idempotency-Key must be 8 to 64 letters, digits, - or _",
            )
        return key

    def start_recorder(
        request: Request, session_id: str, *, streamed: bool
    ) -> metrics.TurnRecorder:
        return metrics.TurnRecorder(
            session_id=session_id,
            streamed=streamed,
            app_version=metrics.clean_header(request.headers.get("x-app-version")),
            network=metrics.clean_header(request.headers.get("x-network-type")),
        )

    async def prepare_turn(
        request: Request,
        session_id: str,
        audio: UploadFile | None,
        text: str | None,
        recorder: metrics.TurnRecorder,
    ) -> tuple[turns.TurnResult, float, float, float]:
        """Everything that can fail with an HTTP status: the upload, speech-to-text, the
        tutor, and saving the turn. Returns the result, the start time and the STT and tutor
        times in ms. A failure is recorded before the error goes on to the app."""
        started = time.monotonic()
        note_upload(request, recorder, started)
        with failures_recorded(request, recorder, started):
            return await run_turn(request, session_id, audio, text, recorder, started)

    def note_upload(request: Request, recorder: metrics.TurnRecorder, started: float) -> None:
        received_at = getattr(request.state, "received_at", None)
        if received_at is not None:
            recorder.upload_ms = metrics.ms_since(received_at, started)

    @contextmanager
    def failures_recorded(
        request: Request, recorder: metrics.TurnRecorder, started: float
    ) -> Iterator[None]:
        try:
            yield
        except HTTPException as exc:
            recorder.fail(exc.status_code, name=getattr(exc, "code", None))
            recorder.total_ms = metrics.ms_since(started)
            recorder.save(request.state.store)
            raise
        except Exception:
            # A bug or an unexpected failure: it becomes a 500, but the metric still counts it.
            recorder.fail(status.HTTP_500_INTERNAL_SERVER_ERROR, name="internal_error")
            recorder.total_ms = metrics.ms_since(started)
            recorder.save(request.state.store)
            raise

    @dataclass
    class Heard:
        """What the learner said (or a turn already answered for this Idempotency-Key)."""

        transcript: str
        audio_path: Path | None
        key: str | None
        stored: turns.TurnResult | None
        heard_at: float
        answer_ms: int | None = None

    async def listen(
        request: Request,
        session_id: str,
        audio: UploadFile | None,
        text: str | None,
        recorder: metrics.TurnRecorder,
        started: float,
    ) -> Heard:
        """The upload and speech-to-text, up to the learner's words."""
        state = request.app.state
        store: Store = request.state.store
        audio_path: Path | None = None

        key = idempotency_key(request)
        if key and (stored := turns.stored_turn(store, session_id, key)):
            # A retry of a turn we already answered: send it again, with no new STT or Claude
            # call, no second saved turn, and no second metrics row.
            recorder.saved = True
            return Heard("", None, key, stored, 0.0)

        answer_ms: int | None = None
        if audio is not None:
            recorder.input_kind = "audio"
            data = await audio.read(MAX_AUDIO_BYTES + 1)
            recorder.upload_bytes = len(data)
            if len(data) > MAX_AUDIO_BYTES:
                raise TurnError(
                    status.HTTP_413_CONTENT_TOO_LARGE, "audio_too_long", "Recording is too long"
                )
            recorder.stage = "stt"
            keeps_audio = bool(settings.keep_audio_days or settings.keep_audio_until_end)
            try:
                audio_path = turns.save_audio(state.settings.data_dir, session_id, data)
                answer_ms = turns.audio_ms(audio_path)
                try:
                    transcript = await turns.transcribe(state.transcriber, audio_path)
                finally:
                    # The recording is not kept once it has been read, unless KEEP_AUDIO_DAYS.
                    if not keeps_audio:
                        audio_path.unlink(missing_ok=True)
                if not keeps_audio:
                    audio_path = None
            except turns.InvalidAudio as exc:
                raise TurnError(
                    status.HTTP_415_UNSUPPORTED_MEDIA_TYPE, "audio_unsupported", str(exc)
                ) from exc
            except turns.UnreadableRecording as exc:
                raise TurnError(
                    status.HTTP_422_UNPROCESSABLE_CONTENT, "audio_unreadable", str(exc)
                ) from exc
            except turns.NoSpeech as exc:
                raise TurnError(
                    status.HTTP_422_UNPROCESSABLE_CONTENT, "no_speech", str(exc)
                ) from exc
            except turns.TranscriptionFailed as exc:
                raise TurnError(
                    status.HTTP_503_SERVICE_UNAVAILABLE, "stt_failed", str(exc)
                ) from exc
        elif text and text.strip():
            transcript = text.strip()
        else:
            raise TurnError(status.HTTP_422_UNPROCESSABLE_CONTENT, "no_input", "Send audio or text")
        heard = time.monotonic()
        recorder.stt_ms = metrics.ms_since(started, heard)
        recorder.stage = "tutor"
        return Heard(transcript, audio_path, key, None, heard, answer_ms)

    def tutor_error(exc: TutorRefused | TutorUnavailable) -> TurnError:
        log.warning("%s", exc)
        if isinstance(exc, TutorRefused):
            return TurnError(
                status.HTTP_502_BAD_GATEWAY, "tutor_refused", "The tutor could not answer"
            )
        return TurnError(
            status.HTTP_503_SERVICE_UNAVAILABLE,
            exc.code,
            UNAVAILABLE_DETAIL.get(exc.code, UNAVAILABLE_DETAIL["tutor_unavailable"]),
        )

    async def run_turn(
        request: Request,
        session_id: str,
        audio: UploadFile | None,
        text: str | None,
        recorder: metrics.TurnRecorder,
        started: float,
    ) -> tuple[turns.TurnResult, float, float, float]:
        state = request.app.state
        store: Store = request.state.store
        heard_in = await listen(request, session_id, audio, text, recorder, started)
        if heard_in.stored:
            return heard_in.stored, started, 0.0, 0.0
        heard = heard_in.heard_at
        try:
            with metrics.usage_scope() as used:
                try:
                    result = await turns.take_turn(
                        store=store,
                        tutor=state.tutor,
                        session_id=session_id,
                        transcript=heard_in.transcript,
                        audio_path=heard_in.audio_path,
                        tutor_name=settings.tutor_name,
                        idempotency_key=heard_in.key,
                        answer_ms=heard_in.answer_ms,
                    )
                    recorder.turn_id = result.turn_id
                finally:
                    # Tokens are spent even when the turn then fails.
                    recorder.usage = used
                    store.add_claude_calls(session_id, used)
        except (TutorRefused, TutorUnavailable) as exc:
            raise tutor_error(exc) from exc
        answered = time.monotonic()
        recorder.tutor_ms = metrics.ms_since(heard, answered)
        recorder.stage = "tts"
        return result, started, (heard - started) * 1000, (answered - heard) * 1000

    @app.post(
        "/sessions/{session_id}/turns",
        dependencies=[Depends(require_user), Depends(allow_turn)],
        response_model=TurnOut,
    )
    async def take_turn(
        request: Request,
        session_id: str = Depends(within_time),
        audio: UploadFile | None = None,
        text: str | None = Form(default=None),
    ) -> TurnOut:
        """Send one spoken turn as a WAV file (field "audio"), or typed text (field "text")."""
        recorder = start_recorder(request, session_id, streamed=False)
        result, started, stt_ms, tutor_ms = await prepare_turn(
            request, session_id, audio, text, recorder
        )
        audio_format, audio_b64 = await speak(request, result.reply)
        spoken = time.monotonic()
        recorder.tts_ms = round((spoken - started) * 1000 - stt_ms - tutor_ms)
        recorder.total_ms = metrics.ms_since(started, spoken)
        if audio_format is None:
            recorder.fail(None, "tts", name="tts_failed")
        recorder.save(request.state.store)
        # Where one turn's time goes, to find the slow stage. No learner text.
        log.info(
            "turn_timing session=%s stt_ms=%d tutor_ms=%d tts_ms=%d total_ms=%d",
            session_id,
            stt_ms,
            tutor_ms,
            (spoken - started) * 1000 - stt_ms - tutor_ms,
            (spoken - started) * 1000,
        )
        return TurnOut(
            turn_id=result.turn_id,
            transcript=result.transcript,
            reply=result.reply,
            corrections=result.corrections,
            end_session=result.end_session,
            action=result.action,
            topic=result.topic,
            words_said=result.words_said,
            audio_format=audio_format,
            audio_base64=audio_b64,
        )

    @app.post(
        "/sessions/{session_id}/turns/stream",
        dependencies=[Depends(require_user), Depends(allow_turn)],
        response_class=StreamingResponse,
        responses={200: {"content": {"application/x-ndjson": {}}}},
    )
    async def take_turn_streamed(
        request: Request,
        session_id: str = Depends(within_time),
        audio: UploadFile | None = None,
        text: str | None = Form(default=None),
        early: bool = Query(
            default=False,
            description="Speak each sentence while the tutor is still writing (ADR 0005 phase 2)",
        ),
    ) -> StreamingResponse:
        """Like /turns, but the reply is spoken sentence by sentence as NDJSON lines:
        `turn`, then one `audio` line per sentence, then `done` (or `audio_error`).

        With `?early=true` the first sentence is spoken while the tutor is still writing:
        `audio` lines (each with its `text`) come first, then `turn` once the tutor has
        finished and the turn is saved, then `done`. A tutor failure before the first
        sentence is an ordinary HTTP error; after it, an `error` line ends the stream."""
        recorder = start_recorder(request, session_id, streamed=True)
        headers = {"Cache-Control": "no-cache", "X-Accel-Buffering": "no"}
        if early:
            started = time.monotonic()
            note_upload(request, recorder, started)
            with failures_recorded(request, recorder, started):
                heard = await listen(request, session_id, audio, text, recorder, started)
                if heard.stored is None:
                    return await start_early_stream(
                        request, session_id, heard, recorder, started, headers
                    )
            # A retry of a turn already answered: the saved turn is sent in the usual order.
            result, stt_ms, tutor_ms = heard.stored, 0.0, 0.0
        else:
            result, started, stt_ms, tutor_ms = await prepare_turn(
                request, session_id, audio, text, recorder
            )
        return StreamingResponse(
            streaming.stream_turn(
                result,
                request.app.state.speaker,
                session_id=session_id,
                started=started,
                stt_ms=stt_ms,
                tutor_ms=tutor_ms,
                recorder=recorder,
                store=request.state.store,
            ),
            media_type="application/x-ndjson",
            # Ask proxies to pass each line on as it is written.
            headers=headers,
        )

    async def start_early_stream(
        request: Request,
        session_id: str,
        heard: Heard,
        recorder: metrics.TurnRecorder,
        started: float,
        headers: dict[str, str],
    ) -> StreamingResponse:
        """Starts the tutor in the background and waits for its first sentence, so that a
        failure before any sound is still an HTTP error. The rest runs inside the stream."""
        state = request.app.state
        store: Store = request.state.store
        queue: asyncio.Queue[streaming.Sentence | turns.TurnResult | streaming.TurnFailed | None]
        queue = asyncio.Queue()
        await turns.prepare_practice(store, state.tutor, session_id)
        tutor_request = turns.tutor_request(
            store, session_id, heard.transcript, settings.tutor_name
        )

        async def produce() -> None:
            try:
                with metrics.usage_scope() as used:
                    try:
                        pieces = state.tutor.respond_stream(
                            tutor_request.history,
                            tutor_request.learner_notes,
                            tutor_request.coaching,
                            **tutor_request.kwargs(),
                        )
                        async for item in streaming.early_events(pieces):
                            if isinstance(item, streaming.Sentence):
                                queue.put_nowait(item)
                                continue
                            recorder.tutor_ms = metrics.ms_since(heard.heard_at)
                            result = turns.save_turn(
                                store,
                                tutor_request,
                                item,
                                transcript=heard.transcript,
                                audio_path=heard.audio_path,
                                idempotency_key=heard.key,
                                answer_ms=heard.answer_ms,
                            )
                            recorder.turn_id = result.turn_id
                            queue.put_nowait(result)
                    finally:
                        # Tokens are spent even when the turn then fails.
                        recorder.usage = used
                        store.add_claude_calls(session_id, used)
            except Exception as exc:  # a cancelled task raises CancelledError: passes through
                queue.put_nowait(streaming.TurnFailed(exc))
            finally:
                queue.put_nowait(None)

        producer = asyncio.create_task(produce())
        acknowledger: Acknowledger | None = state.acknowledger
        ack = acknowledger.pick(heard.transcript) if acknowledger else None
        first: streaming.Sentence | turns.TurnResult | streaming.TurnFailed | None = None
        # A new app asks for the learner's words first (X-Stream-Heard: 1): the stream then starts
        # at once, and a tutor failure before the first sentence arrives as an `error` line.
        show_heard = request.headers.get("x-stream-heard") == "1"
        if ack is None and not show_heard:
            first = await queue.get()
            if first is None:  # the tutor ended without saying anything
                first = streaming.TurnFailed(TutorRefused("Claude gave no reply"))
            if isinstance(first, streaming.TurnFailed):
                await producer
                if isinstance(first.error, TutorRefused | TutorUnavailable):
                    raise tutor_error(first.error) from first.error
                raise first.error
        recorder.stage = "tts"
        return StreamingResponse(
            streaming.stream_turn_early(
                first,
                queue,
                producer,
                state.speaker,
                session_id=session_id,
                started=started,
                stt_ms=(heard.heard_at - started) * 1000,
                recorder=recorder,
                store=store,
                ack=ack,
                ack_format=acknowledger.audio_format if acknowledger else "mp3",
                heard=heard.transcript if show_heard else None,
            ),
            media_type="application/x-ndjson",
            headers=headers,
        )

    @app.post("/sessions/{session_id}/extend", response_model=ExtendOut)
    async def extend_session(
        request: Request, session_id: str = Depends(open_session)
    ) -> ExtendOut:
        """ "Keep going: 5 more minutes": once, when the time is up. A second one, a session
        without a time limit, or one whose time is not up yet gets 409 with a code. After the
        extra time, a turn is still refused at three times the chosen length."""
        store: Store = request.state.store
        refused = {
            "no_time_limit": "This talk has no time limit.",
            "already_extended": "You already had the extra five minutes.",
            "not_time_yet": "There is still time left.",
        }
        result = store.extend_session(session_id, EXTENSION_MINUTES)
        if result != "ok":
            raise TurnError(status.HTTP_409_CONFLICT, result, refused[result])
        left = store.minutes_left(session_id)
        return ExtendOut(minutes_left=left or 0.0, extension_minutes=EXTENSION_MINUTES)

    def summary_error(exc: Exception) -> TurnError:
        if isinstance(exc, TutorRefused):
            return TurnError(status.HTTP_502_BAD_GATEWAY, "tutor_refused", "Could not summarise")
        assert isinstance(exc, TutorUnavailable)
        log.warning("%s", exc)
        return TurnError(
            status.HTTP_503_SERVICE_UNAVAILABLE,
            exc.code,
            UNAVAILABLE_DETAIL.get(exc.code, UNAVAILABLE_DETAIL["tutor_unavailable"]),
        )

    async def make_review(app_: FastAPI, store: Store, session_id: str) -> SessionReview:
        """The one Claude call that summarises a talk. Tokens are counted even when it fails."""
        try:
            with metrics.usage_scope() as used:
                try:
                    review: SessionReview = await app_.state.tutor.summarize(
                        store.history(session_id),
                        known_facts_with_topic(store, session_id),
                        session_id=session_id,
                    )
                    return review
                finally:
                    store.add_claude_calls(session_id, used)
        except (TutorRefused, TutorUnavailable) as exc:
            raise summary_error(exc) from exc

    def finish_session(store: Store, session_id: str, review: SessionReview) -> SessionEndOut:
        """Saves the summary and builds the end-of-session answer."""
        store.end_session(session_id, review)
        if settings.keep_audio_until_end and not settings.keep_audio_days:
            store.delete_session_audio(session_id, settings.data_dir)
        log_session_cost(store, session_id)
        tip = wording_tip_after(store, session_id, review)
        todays = words_out(store)
        learner_words, tutor_words = store.word_counts(session_id)
        # The session is already saved: a stats failure must not turn the summary into
        # a 500 (a retry would get 409), so fall back to "no streak shown".
        try:
            progress = practice_stats(store)
            streak, practised_today = progress.current_streak_days, progress.practised_today
        except Exception:
            log.exception("Could not compute the practice streak")
            streak, practised_today = 0, False
        summary = SessionSummary(**review.model_dump(exclude={"profile_updates", "tone_notes"}))
        return SessionEndOut(
            current_streak_days=streak,
            practised_today=practised_today,
            session_id=session_id,
            learner_words=learner_words,
            tutor_words=tutor_words,
            learner_word_share=round(learner_words / max(learner_words + tutor_words, 1), 2),
            tone_tip=tip,
            words=todays if todays.total else None,
            words_said=store.words_said_in(session_id),
            spoken=spoken.build(summary),
            **summary.model_dump(),
        )

    @app.post(
        "/sessions/{session_id}/end",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=SessionEndOut | SummaryOut,
        responses={202: {"model": SummaryOut}},
    )
    async def end_session(
        request: Request, response: Response, session_id: str = Depends(open_session)
    ) -> SessionEndOut | SummaryOut:
        """Ends the talk. By default the answer is the whole summary (the app waits for it).
        With `?background=true` the talk is saved as ended at once (202) and the summary is made
        in the background: ask GET /sessions/{id}/summary for it."""
        store: Store = request.state.store
        if request.query_params.get("background", "").lower() in ("1", "true", "yes"):
            store.begin_end(session_id)
            launch_summary(request.app, store, session_id)
            response.status_code = status.HTTP_202_ACCEPTED
            return SummaryOut(status="pending")
        review = await make_review(request.app, store, session_id)
        done = finish_session(store, session_id, review)
        store.save_end_result(session_id, done.model_dump_json())  # fetchable later too
        return done

    summary_tasks: set[asyncio.Task[None]] = set()

    def launch_summary(app_: FastAPI, store: Store, session_id: str) -> None:
        async def run() -> None:
            try:
                review = await make_review(app_, store, session_id)
                if not store.claim_summary(session_id):
                    return  # another run already saved it (a retry overtook this one)
                done = finish_session(store, session_id, review)
                store.save_end_result(session_id, done.model_dump_json())
            except Exception:  # the talk stays saved; the app can offer Try again
                log.exception("The summary could not be made in the background")
                store.fail_summary(session_id)

        task = asyncio.create_task(run())
        summary_tasks.add(task)
        task.add_done_callback(summary_tasks.discard)

    @app.get(
        "/sessions/{session_id}/summary",
        dependencies=[Depends(require_user)],
        response_model=SummaryOut,
    )
    async def get_summary(request: Request, session_id: str) -> SummaryOut:
        """The summary of an ended talk: `pending` while it is being made, `ready` with the
        answer (the same as POST /end gives), or `failed` (see POST .../summary/retry)."""
        found = request.state.store.end_state(session_id, SUMMARY_STUCK_AFTER)
        if found is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "session_not_found", "Session not found")
        state, saved = found
        if state == "open":
            raise TurnError(status.HTTP_409_CONFLICT, "session_not_ended", "Not ended yet")
        if state == "ready" and saved is None:
            raise TurnError(
                status.HTTP_404_NOT_FOUND, "summary_not_found", "This talk has no saved summary"
            )
        return SummaryOut(
            status=state,
            result=SessionEndOut.model_validate_json(saved) if saved else None,
        )

    @app.post(
        "/sessions/{session_id}/summary/retry",
        dependencies=[Depends(require_user), Depends(needs_consent)],
        response_model=SummaryOut,
        status_code=202,
    )
    async def retry_summary(request: Request, session_id: str) -> SummaryOut:
        """Try again after a failed summary. 409 unless the summary had failed."""
        store: Store = request.state.store
        found = store.end_state(session_id, SUMMARY_STUCK_AFTER)  # a stuck one counts as failed
        if found is None:
            raise TurnError(status.HTTP_404_NOT_FOUND, "session_not_found", "Session not found")
        if not store.restart_summary(session_id):
            raise TurnError(
                status.HTTP_409_CONFLICT, "summary_not_failed", "The summary did not fail"
            )
        launch_summary(request.app, store, session_id)
        return SummaryOut(status="pending")

    return app


def app_factory() -> FastAPI:
    """Entry point for uvicorn: `uvicorn app.main:app_factory --factory`."""
    logging.basicConfig(level=logging.INFO)
    return create_app()
