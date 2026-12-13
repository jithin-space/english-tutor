"""Streaks and speaking stats, with a fixed clock and no paid calls."""

from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.config import Settings
from app.main import create_app
from app.stats import SessionActivity, compute_stats, current_streak, longest_streak
from app.store import Store

from .conftest import TOKEN

IST = ZoneInfo("Asia/Kolkata")
TODAY = date(2026, 12, 11)


def session(
    day: date, hour: int = 12, words: int = 100, fillers: int = 0, restarts: int = 0, minutes=0.0
):
    """A practice session at `hour` local (IST) time on `day`, stored in UTC."""
    local = datetime(day.year, day.month, day.day, hour, 0, tzinfo=IST)
    return SessionActivity(local.astimezone(UTC), words, fillers, restarts, minutes)


def days_ago(n: int) -> date:
    return TODAY - timedelta(days=n)


def stats(*sessions: SessionActivity):
    return compute_stats(list(sessions), TODAY, IST)


def test_no_sessions_is_all_zeros():
    result = stats()
    assert result.current_streak_days == 0
    assert result.longest_streak_days == 0
    assert result.practised_today is False
    assert result.practice_days_last_7 == result.practice_days_last_30 == 0
    assert result.total_sessions == result.total_learner_words == 0
    assert len(result.last_7_days) == 7
    assert all(d.sessions == 0 and d.fillers_per_100_words is None for d in result.last_7_days)
    assert result.rates_last_7_days.fillers_per_100_words is None


def test_two_sessions_on_one_day_count_as_one_day():
    result = stats(session(TODAY, hour=9), session(TODAY, hour=20))
    assert result.current_streak_days == 1
    assert result.practice_days_last_7 == 1
    assert result.total_sessions == 2
    assert result.last_7_days[-1].sessions == 2


def test_streak_counts_consecutive_days_up_to_today():
    result = stats(*(session(days_ago(n)) for n in range(4)))
    assert result.current_streak_days == 4
    assert result.practised_today is True


def test_yesterday_still_counts_before_todays_practice():
    result = stats(session(days_ago(1)), session(days_ago(2)))
    assert result.current_streak_days == 2
    assert result.practised_today is False


def test_a_gap_resets_the_current_streak_but_longest_is_kept():
    result = stats(*(session(days_ago(n)) for n in (0, 1, 5, 6, 7, 8)))
    assert result.current_streak_days == 2
    assert result.longest_streak_days == 4


def test_two_days_without_practice_means_streak_zero():
    result = stats(session(days_ago(2)), session(days_ago(3)))
    assert result.current_streak_days == 0
    assert result.longest_streak_days == 2


def test_session_just_after_midnight_ist_lands_on_the_ist_day():
    # 00:30 IST on 11 Dec is 19:00 UTC on 10 Dec.
    after_midnight = session(TODAY, hour=0)
    assert after_midnight.started_at.date() == days_ago(1)
    result = stats(after_midnight)
    assert result.practised_today is True
    assert result.last_7_days[-1].sessions == 1
    assert result.last_7_days[-2].sessions == 0


def test_naive_database_timestamps_are_read_as_utc():
    naive = datetime(2026, 12, 10, 19, 0)  # 00:30 IST on 11 Dec
    result = compute_stats([SessionActivity(naive, 10, 0, 0)], TODAY, IST)
    assert result.practised_today is True


def test_practice_day_windows():
    result = stats(session(days_ago(6)), session(days_ago(7)), session(days_ago(29)))
    assert result.practice_days_last_7 == 1
    assert result.practice_days_last_30 == 3
    assert stats(session(days_ago(30))).practice_days_last_30 == 0


def test_fillers_and_restarts_per_100_words_and_the_trend():
    result = stats(
        session(days_ago(1), words=200, fillers=10, restarts=2),
        session(days_ago(2), words=100, fillers=5, restarts=0),
        session(days_ago(9), words=100, fillers=20, restarts=10),
    )
    day = result.last_7_days[-2]  # yesterday
    assert (day.learner_words, day.fillers_per_100_words, day.restarts_per_100_words) == (
        200,
        5.0,
        1.0,
    )
    assert result.last_7_days[-1].fillers_per_100_words is None  # no words today
    assert result.rates_last_7_days.fillers_per_100_words == 5.0  # 15 fillers in 300 words
    assert result.rates_last_7_days.restarts_per_100_words == pytest.approx(0.7)
    assert result.rates_previous_7_days.fillers_per_100_words == 20.0
    assert result.rates_previous_7_days.restarts_per_100_words == 10.0
    assert result.total_learner_words == 400


def test_streak_helpers():
    assert current_streak(set(), TODAY) == 0
    assert longest_streak(set()) == 0
    assert longest_streak({days_ago(0), days_ago(2), days_ago(3)}) == 2


# --- Store query and API ---------------------------------------------------


def test_store_counts_only_sessions_with_enough_learner_turns(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    short, long = store.create_session(), store.create_session()
    for _ in range(2):
        store.add_turn(short, "learner", "one two three")
        store.add_turn(short, "tutor", "reply")
    for _ in range(3):
        store.add_turn(long, "learner", "one two three")
        store.add_turn(long, "tutor", "reply with many more words")
    [only] = store.practice_sessions(min_learner_turns=3)
    assert only.learner_words == 9  # tutor words are not counted
    assert len(store.practice_sessions(min_learner_turns=2)) == 2


def make_client(tmp_path, fakes, now: datetime, **settings):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path, **settings)
    app = create_app(
        config, transcriber=transcriber, tutor=tutor, speaker=speaker, clock=lambda: now
    )
    return TestClient(app, headers={"Authorization": f"Bearer {TOKEN}"})


def practise(client, turns: int) -> str:
    session_id = client.post("/sessions").json()["session_id"]
    for _ in range(turns):
        client.post(f"/sessions/{session_id}/turns", data={"text": "I go to office today"})
    return session_id


NOW = datetime(2026, 12, 11, 8, 0, tzinfo=UTC)  # 13:30 IST


def test_stats_endpoint_and_end_response_agree(tmp_path, fakes):
    now = datetime.now(UTC)  # sessions are stamped with the real clock
    today = now.astimezone(ZoneInfo("Asia/Kolkata")).date().isoformat()
    with make_client(tmp_path, fakes, now) as client:
        assert client.get("/stats").json()["current_streak_days"] == 0
        session_id = practise(client, turns=3)
        stats_now = client.get("/stats").json()
        assert stats_now["current_streak_days"] == 1
        assert stats_now["practised_today"] is True
        assert stats_now["total_sessions"] == 1
        assert stats_now["last_7_days"][-1]["date"] == today
        ended = client.post(f"/sessions/{session_id}/end").json()
        assert ended["current_streak_days"] == 1
        assert ended["practised_today"] is True
        assert ended["learner_words"] > 0  # existing fields are unchanged


def test_a_session_of_two_turns_does_not_count_by_default(tmp_path, fakes):
    with make_client(tmp_path, fakes, NOW) as client:
        practise(client, turns=2)
        assert client.get("/stats").json()["practised_today"] is False


def test_practice_min_turns_is_configurable(tmp_path, fakes):
    with make_client(tmp_path, fakes, datetime.now(UTC), practice_min_turns=1) as client:
        practise(client, turns=1)
        assert client.get("/stats").json()["practised_today"] is True


def test_stats_use_the_learner_time_zone(tmp_path, fakes):
    # 20:00 UTC on 10 Dec is already 11 Dec in India but still the 10th in Berlin.
    late = datetime(2026, 12, 10, 20, 0, tzinfo=UTC)
    with make_client(tmp_path, fakes, late) as client:
        practise(client, turns=3)
        assert client.get("/stats").json()["last_7_days"][-1]["date"] == "2026-12-11"
    with make_client(tmp_path / "b", fakes, late, learner_timezone="Europe/Berlin") as client:
        practise(client, turns=3)
        # Berlin is UTC+1: 21:00 on 10 Dec.
        assert client.get("/stats").json()["last_7_days"][-1]["date"] == "2026-12-10"


def test_stats_need_the_token(tmp_path, fakes):
    with make_client(tmp_path, fakes, NOW) as client:
        assert client.get("/stats", headers={"Authorization": "Bearer wrong"}).status_code == 401


def test_unknown_time_zone_fails_at_startup_with_a_clear_message():
    with pytest.raises(ValidationError, match="not a known IANA time zone"):
        Settings(api_token=TOKEN, learner_timezone="Mars/Olympus")


def test_end_still_returns_the_summary_if_the_streak_query_fails(tmp_path, fakes, monkeypatch):
    with make_client(tmp_path, fakes, NOW) as client:
        session_id = practise(client, turns=3)

        def broken(*_args, **_kwargs):
            raise RuntimeError("database is locked")

        monkeypatch.setattr(client.app.state.store, "practice_sessions", broken)
        response = client.post(f"/sessions/{session_id}/end")
        assert response.status_code == 200
        body = response.json()
        assert body["current_streak_days"] == 0 and body["practised_today"] is False
        assert body["summary"]  # the real summary is still there
        # The session did end: a retry is a conflict, not a second summary.
        assert client.post(f"/sessions/{session_id}/end").status_code == 409


def test_minutes_add_up_per_day_and_over_the_week():
    sessions = [
        session(TODAY, 9, minutes=10.5),
        session(TODAY, 18, minutes=4.0),
        session(days_ago(3), minutes=20.0),
        session(days_ago(7), minutes=99.0),  # outside the 7 days
    ]
    result = compute_stats(sessions, TODAY, IST)
    assert result.last_7_days[-1].minutes == 14.5
    assert result.minutes_last_7 == 34.5
    assert compute_stats([], TODAY, IST).minutes_last_7 == 0.0


def test_active_minutes_run_to_the_last_answer_and_are_capped():
    from app.store import active_minutes

    start = datetime(2026, 12, 11, 9, 0)
    assert active_minutes(start, start + timedelta(minutes=7, seconds=30)) == 7.5
    assert active_minutes(start, start + timedelta(hours=5)) == 60.0
    assert active_minutes(start, start - timedelta(minutes=1)) == 0.0
