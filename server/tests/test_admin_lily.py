"""How Lily is working: counts only, overall and per person (#263)."""

import pytest
from fastapi.testclient import TestClient

from app import admin
from app.config import Settings
from app.db import UserRow, utcnow
from app.main import create_app
from app.opening import Offer
from app.plan import MAX_SKIPS
from app.tutor import TutorUnavailable

from .conftest import TOKEN
from .test_plan import review
from .test_topic import start


@pytest.fixture(autouse=True)
def no_login_delay(monkeypatch):
    monkeypatch.setattr(admin, "WRONG_TOKEN_DELAY", 0)


@pytest.fixture
def app(tmp_path, fakes):
    transcriber, tutor, speaker = fakes
    config = Settings(api_token=TOKEN, data_dir=tmp_path, admin_enabled=True)
    app = create_app(config, transcriber=transcriber, tutor=tutor, speaker=speaker)
    with TestClient(app):
        yield app


def since():
    from datetime import timedelta

    return utcnow() - timedelta(days=1)


def ended(store, *patterns):
    sid = store.create_session()
    store.add_turn(sid, "learner", "hello")
    store.end_session(sid, review(*patterns))


def test_three_skips_count_one_dropped_step(app):
    store = app.state.store.for_user(1)
    ended(store, "articles")
    target = store.get_plan()[0].steps[0]
    for _ in range(MAX_SKIPS):
        store.skip_plan_step(target.id)
    assert store.lily_event_counts(since()).get("step_dropped") == 1


def test_a_plan_change_told_to_the_learner_is_counted(app):
    store = app.state.store.for_user(1)
    ended(store, "articles")
    assert store.lily_event_counts(since()).get("plan_change", 0) == 0
    ended(store, "past_tense")
    ended(store, "past_tense")
    ended(store, "past_tense")
    assert store.lily_event_counts(since()).get("plan_change", 0) >= 1


def test_the_plain_greeting_after_a_failed_claude_call_is_counted(client, fakes, app):
    fakes[1].error = TutorUnavailable("down", code="tutor_unavailable")
    assert start(client, topic="football", topic_mode="free").status_code == 200
    counts = client.app.state.store.for_user(1).lily_event_counts(since())
    assert counts.get("plain_fallback") == 1


def test_answered_suggestions_are_counted_by_person(app):
    root = app.state.store
    with root._db() as db, db.begin():
        db.add(UserRow(id=2, display_name="Ben"))
    offer = Offer(ref="sabc", kind="step", type="topic", title="T", why="", topic="T")
    one, two = root.for_user(1), root.for_user(2)
    one.accept_offer(one.create_session(offer=offer))
    for store in (one, two):
        store.decline_offer(store.create_session(offer=offer))
    store = root.for_user(1)
    assert store.offer_counts(since()) == {"accepted": 1, "declined": 2}
    assert store.offer_counts(since(), 2) == {"declined": 1}


def test_the_dashboard_shows_the_counts_and_never_a_word_a_learner_said(app):
    root = app.state.store
    with root._db() as db, db.begin():
        db.add(UserRow(id=2, display_name="Ben"))
    offer = Offer(
        ref="sabc", kind="step", type="topic", title="SECRET-TITLE", why="", topic="SECRET-TOPIC"
    )
    ben = root.for_user(2)
    ben.accept_offer(ben.create_session(offer=offer))
    ben.decline_offer(ben.create_session(offer=offer))
    ben.add_lily_event("plain_fallback")
    browser = TestClient(app, base_url="http://localhost", follow_redirects=False)
    assert browser.post("/admin/login", data={"token": TOKEN}).status_code == 303
    html = browser.get("/admin").text
    assert "How Lily works" in html and "Suggestions accepted" in html
    assert "Steps dropped after 3 skips" in html and "Plans changed by a rule" in html
    assert "Plain rule used instead of Claude" in html and "50%" in html
    assert "Talks extended by 5 minutes" in html and "after the hard stop" in html
    assert "Ben" in html
    for secret in ("SECRET-TITLE", "SECRET-TOPIC"):
        assert secret not in html
    assert "By stage" not in html  # no failed turns, so no stage line
