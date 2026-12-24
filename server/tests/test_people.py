"""The numbers behind the admin People page (issues #232 to #234)."""

from dataclasses import asdict
from datetime import UTC, date, datetime, timedelta

import pytest

from app import cost
from app.config import Settings
from app.db import TurnRow, UserRow, utcnow
from app.metrics import Sample
from app.people import (
    Inputs,
    attention_chips,
    build_people,
    build_person,
    fetch,
    sort_rows,
)
from app.profile import Profile
from app.schemas import Correction, ErrorPattern, SessionReview
from app.store import Store

from .conftest import TOKEN

TODAY = date(2026, 12, 23)
NOW = datetime(2026, 12, 23, 9, 0, tzinfo=UTC)
PRICES = cost.Prices(3.0, 0.3, 3.75, 15.0)


def settings(**kw) -> Settings:
    return Settings(api_token=TOKEN, data_dir="/tmp/x", **{"require_consent": True, **kw})


def chips(**kw):
    base = dict(
        settings=settings(),
        today=TODAY,
        joined=TODAY - timedelta(days=20),
        last_practice=TODAY,
        disabled=False,
        turns=50,
        failed_percent=0.0,
        today_turns=0,
        daily_limit=200,
        consent_version=1,
    )
    return [c.kind for c in attention_chips(**{**base, **kw})]


# --- #234: each rule and its boundary ---


def test_quiet_starts_at_the_threshold_day():
    assert chips(last_practice=TODAY - timedelta(days=4)) == []
    assert chips(last_practice=TODAY - timedelta(days=5)) == ["quiet"]
    # Never practised: the days since joining count.
    assert chips(last_practice=None, joined=TODAY - timedelta(days=4)) == []
    assert chips(last_practice=None, joined=TODAY - timedelta(days=5)) == ["quiet"]


def test_failing_needs_more_than_the_percent_and_a_few_turns():
    assert chips(failed_percent=10.0) == []
    assert chips(failed_percent=10.1) == ["failing"]
    assert chips(failed_percent=50.0, turns=4) == []  # too few turns to mean anything
    assert chips(failed_percent=50.0, turns=5) == ["failing"]
    assert chips(failed_percent=None, turns=0) == []


def test_near_limit_at_80_percent_and_never_when_unlimited():
    assert chips(today_turns=159) == []
    assert chips(today_turns=160) == ["near_limit"]
    assert chips(today_turns=500, daily_limit=0) == []


def test_consent_marks_follow_the_current_notice():
    assert chips(consent_version=None) == ["no_consent"]
    assert chips(consent_version=0) == []  # the owner is recorded as 0 and is never asked
    assert chips(settings=settings(consent_version=3), consent_version=0) == []
    assert chips(settings=settings(consent_version=2), consent_version=1) == ["old_consent"]
    assert chips(settings=settings(consent_version=2), consent_version=2) == []
    assert chips(settings=settings(require_consent=False), consent_version=None) == []


def test_thresholds_are_settings_and_a_turned_off_person_gets_no_marks():
    custom = settings(
        attention_quiet_days=2, attention_failed_percent=1, attention_limit_percent=50
    )
    assert chips(settings=custom, last_practice=TODAY - timedelta(days=2)) == ["quiet"]
    assert chips(settings=custom, failed_percent=1.5) == ["failing"]
    assert chips(settings=custom, today_turns=100) == ["near_limit"]
    assert chips(disabled=True, consent_version=None, last_practice=None) == []


# --- #232: one row per person ---


def sample(user_id: int, *, failed: bool = False, total_ms: int | None = 3000) -> Sample:
    return Sample(
        created_at=NOW - timedelta(hours=1),
        session_id="s",
        upload_bytes=None,
        upload_ms=None,
        stt_ms=None,
        tutor_ms=None,
        tts_ms=None,
        first_audio_ms=None,
        first_sound_ms=None,
        total_ms=None if failed else total_ms,
        input_tokens=None,
        cache_read_tokens=None,
        output_tokens=None,
        error_stage="tutor" if failed else None,
        error_name="tutor_timeout" if failed else None,
        app_version=None,
        network=None,
        user_id=user_id,
    )


@pytest.fixture
def store(tmp_path):
    root = Store.for_data_dir(tmp_path)
    with root._db() as db, db.begin():
        db.add(UserRow(id=2, display_name="Ben"))
        db.add(UserRow(id=3, display_name="Cara"))
    return root


def talk(user: Store, topic=None, turns=3, text="I went to office yesterday", corrections=()):
    sid = user.create_session(topic=topic)
    for _ in range(turns):
        user.add_exchange(
            sid,
            learner_text=text,
            audio_path=None,
            corrections=list(corrections),
            tutor_reply="Tell me more.",
        )
    return sid


def review(*patterns: str) -> SessionReview:
    return SessionReview(
        summary="ok",
        strengths=[],
        errors=[
            ErrorPattern(pattern=p, example="EXAMPLE-SENTENCE", fix="FIX-SENTENCE")
            for p in patterns
        ],
        focus_next=["Past tense"],
        focus_titles=["Past tense"],
        profile_updates=[],
    )


def test_a_person_with_no_sessions_has_a_quiet_empty_row(store):
    cfg = settings()
    data = fetch(store, cfg, NOW - timedelta(days=14), NOW)
    rows = build_people(data, cfg, NOW, 14, PRICES)
    assert [r.name for r in rows][1:] == ["Ben", "Cara"]
    ben = next(r for r in rows if r.name == "Ben")
    assert ben.last_practice is None and ben.days_practised == 0 and ben.minutes == 0
    assert ben.failed_percent is None and ben.p95_ms is None and ben.cost_usd == 0.0
    assert ben.bars == [0.0] * 14 and ben.streak == 0
    assert "no_consent" in [c.kind for c in ben.chips]


def test_the_row_counts_days_minutes_failures_speed_and_cost(store):
    cfg = settings()
    ben = store.for_user(2)
    talk(ben, turns=4)
    samples = [sample(2, total_ms=1000 * n) for n in range(1, 20)] + [sample(2, failed=True)]
    calls = [
        cost.CallRecord(NOW, "s", "turn", 1_000_000, 0, 0, 100_000, "m", user_id=2),
        cost.CallRecord(NOW, "s", "turn", 1_000_000, 0, 0, 0, "m", user_id=3),
    ]
    data = Inputs(
        accounts=store.admin_people_accounts(),
        sessions=store.admin_people_sessions(cfg.practice_min_turns),
        samples=samples,
        calls=calls,
        turns_today={2: 160},
    )
    now = utcnow()
    rows = {r.name: r for r in build_people(data, cfg, now, 14, PRICES)}
    b = rows["Ben"]
    assert b.days_practised == 1 and b.streak == 1 and b.bars[-1] >= 0
    assert (b.turns, b.failed, b.failed_percent) == (20, 1, 5.0)
    assert b.p95_ms == 19000
    assert b.cost_usd == pytest.approx(3.0 + 1.5)
    assert rows["Cara"].cost_usd == pytest.approx(3.0)
    assert [c.kind for c in b.chips if c.kind == "near_limit"] == ["near_limit"]
    # Cara never practised: someone else's turns never count for her.
    assert rows["Cara"].turns == 0 and rows["Cara"].days_practised == 0


def test_sorting_puts_marked_people_first_then_last_practice_then_cost(store):
    cfg = settings()
    talk(store.for_user(3))
    data = fetch(store, cfg, utcnow() - timedelta(days=14), utcnow())
    rows = build_people(data, cfg, utcnow(), 14, PRICES)
    by_look = [r.name for r in sort_rows(rows, "look")]
    assert by_look[0] in {"Ben", "Cara"} and set(by_look) == {r.name for r in rows}
    assert [r.name for r in sort_rows(rows, "last")][0] == "Cara"  # the only one who practised
    rows[1].cost_usd, rows[2].cost_usd = 1.0, 9.0
    assert sort_rows(rows, "cost")[0] is rows[2]


# --- #233: one person ---


def age_turns(store: Store, user_id: int, days: int) -> None:
    with store._db() as db, db.begin():
        for turn in db.query(TurnRow).all():
            turn.created_at = utcnow() - timedelta(days=days)


def test_mistake_types_have_counts_a_trend_and_a_fixed_mark(store):
    cfg = settings()
    ben = store.for_user(2)
    fix = Correction(original="I go", corrected="I went", explanation="E", pattern="past_tense")
    art = Correction(original="a", corrected="the", explanation="E", pattern="articles")
    # Two weeks ago: five past-tense fixes. This week: two.
    old = talk(ben, corrections=[fix, fix])
    old2 = talk(ben, corrections=[fix])
    ben.end_session(old, review("past_tense", "articles"))
    ben.end_session(old2, review("past_tense"))
    with store._db() as db, db.begin():
        for turn in db.query(TurnRow).all():
            turn.created_at = utcnow() - timedelta(days=10)
    recent = talk(ben, turns=1, corrections=[fix, art])
    ben.end_session(recent, review("past_tense", "articles"))

    now = utcnow()
    data = fetch(store, cfg, now - timedelta(days=30), now)
    row = next(r for r in build_people(data, cfg, now, 14, PRICES) if r.user_id == 2)
    detail = build_person(store, cfg, row, data.sessions, now, None)
    by = {m.pattern: m for m in detail.mistakes}
    assert (by["past_tense"].before, by["past_tense"].now) == (9, 1)
    assert by["past_tense"].trend == "fewer" and not by["past_tense"].fixed
    assert (by["articles"].before, by["articles"].now, by["articles"].trend) == (0, 1, "more")
    assert detail.mistakes[0].pattern == "past_tense"  # most frequent first
    assert detail.speech.before is not None and detail.speech.now is not None
    assert detail.practised_today and detail.bars[-1][0] == row.last_practice


def test_a_pattern_not_corrected_for_two_weeks_is_fixed(store):
    cfg = settings()
    ben = store.for_user(2)
    fix = Correction(original="a", corrected="b", explanation="E", pattern="word_choice")
    sid = talk(ben, corrections=[fix])
    ben.end_session(sid, review("word_choice"))
    with store._db() as db, db.begin():
        for turn in db.query(TurnRow).all():
            turn.created_at = utcnow() - timedelta(days=20)
        from app.db import ErrorLogRow

        for e in db.query(ErrorLogRow).all():
            e.last_seen = utcnow() - timedelta(days=20)
    now = utcnow()
    data = fetch(store, cfg, now - timedelta(days=30), now)
    row = next(r for r in build_people(data, cfg, now, 14, PRICES) if r.user_id == 2)
    detail = build_person(store, cfg, row, data.sessions, now, None)
    assert [m.fixed for m in detail.mistakes] == [True]


def test_the_detail_page_of_a_new_person_is_empty_not_broken(store):
    cfg = settings()
    now = utcnow()
    data = fetch(store, cfg, now - timedelta(days=30), now)
    row = next(r for r in build_people(data, cfg, now, 14, PRICES) if r.user_id == 3)
    detail = build_person(store, cfg, row, data.sessions, now, None)
    assert detail.mistakes == [] and detail.feedback == [] and not detail.practised_today
    assert detail.speech.now is None and detail.speech.trend is None
    assert 1 <= len(detail.bars) <= 30 and all(m == 0 for _, m in detail.bars)


def test_feedback_is_the_persons_own_and_only_theirs(store):
    cfg = settings()
    ben, cara = store.for_user(2), store.for_user(3)
    ben.save_feedback(
        None,
        kind="idea",
        rating=None,
        text="Please add dark mode",
        app_version=None,
        device_model=None,
        network=None,
    )
    cara.save_feedback(
        None,
        kind="bug",
        rating=None,
        text="CARA-ONLY note",
        app_version=None,
        device_model=None,
        network=None,
    )
    now = utcnow()
    data = fetch(store, cfg, now - timedelta(days=30), now)
    row = next(r for r in build_people(data, cfg, now, 14, PRICES) if r.user_id == 2)
    detail = build_person(store, cfg, row, data.sessions, now, None)
    assert [f.text for f in detail.feedback] == ["Please add dark mode"]


# --- privacy: no transcript, example, fix or profile text reaches the page data ---

SECRETS = [
    "TRANSCRIPT-ZANZIBAR",
    "EXAMPLE-SENTENCE",
    "FIX-SENTENCE",
    "GOAL-SECRET-TEXT",
    "JOB-SECRET-TEXT",
    "INTEREST-SECRET-TEXT",
    "TUTOR-LINE-SECRET",
    "EXPLAIN-SECRET",
    "ORIGINAL-SECRET",
]


def test_no_conversation_or_profile_text_can_reach_the_people_data(store):
    cfg = settings()
    ben = store.for_user(2)
    ben.save_profile(
        Profile(
            display_name="Ben",
            goals="GOAL-SECRET-TEXT",
            job_domain="JOB-SECRET-TEXT",
            interests=["INTEREST-SECRET-TEXT"],
        )
    )
    fix = Correction(
        original="ORIGINAL-SECRET",
        corrected="FIX-SENTENCE",
        explanation="EXPLAIN-SECRET",
        pattern="articles",
    )
    sid = ben.create_session(topic="TRANSCRIPT-ZANZIBAR")
    for _ in range(3):
        ben.add_exchange(
            sid,
            learner_text="TRANSCRIPT-ZANZIBAR",
            audio_path=None,
            corrections=[fix],
            tutor_reply="TUTOR-LINE-SECRET",
        )
    ben.end_session(sid, review("articles"))
    now = utcnow()
    data = fetch(store, cfg, now - timedelta(days=30), now)
    rows = build_people(data, cfg, now, 30, PRICES)
    row = next(r for r in rows if r.user_id == 2)
    detail = build_person(store, cfg, row, data.sessions, now, None)
    blob = repr([asdict(r) for r in rows]) + repr(asdict(detail)) + repr(data)
    for secret in SECRETS:
        assert secret not in blob, secret
