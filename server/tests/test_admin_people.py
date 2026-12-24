"""The admin People pages (issues #232 to #234)."""

import pytest
from fastapi.testclient import TestClient

from app import admin
from app import admin_people as people_view
from app.config import Settings
from app.db import LearningPlanRow, UserRow
from app.main import create_app
from app.schemas import Correction, ErrorPattern, SessionReview

from .conftest import TOKEN

SECRETS = [
    "TRANSCRIPT-ZANZIBAR",
    "EXAMPLE-SENTENCE",
    "FIX-SENTENCE",
    "GOAL-SECRET-TEXT",
    "TUTOR-LINE-SECRET",
    "EXPLAIN-SECRET",
]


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


@pytest.fixture
def browser(app):
    client = TestClient(app, base_url="http://localhost", follow_redirects=False)
    assert client.post("/admin/login", data={"token": TOKEN}).status_code == 303
    return client


def add_people(app) -> None:
    root = app.state.store
    with root._db() as db, db.begin():
        db.add(UserRow(id=2, display_name="Ben <b>bold</b>"))
        db.add(UserRow(id=3, display_name="Cara"))
    ben = root.for_user(2)
    fix = Correction(
        original="ORIGINAL-SECRET",
        corrected="FIX-SENTENCE",
        explanation="EXPLAIN-SECRET",
        pattern="past_tense",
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
    ben.end_session(
        sid,
        SessionReview(
            summary="GOAL-SECRET-TEXT",
            strengths=[],
            errors=[
                ErrorPattern(pattern="past_tense", example="EXAMPLE-SENTENCE", fix="FIX-SENTENCE")
            ],
            focus_next=["x"],
            profile_updates=[],
        ),
    )
    ben.save_feedback(
        None,
        kind="idea",
        rating=5,
        topics=["voice", "idea"],
        text='Show the streak <script>alert("x")</script>',
        app_version=None,
        device_model=None,
        network=None,
    )


def test_pages_need_the_sign_in_and_admin_must_be_on(app, tmp_path, fakes):
    anon = TestClient(app, base_url="http://localhost", follow_redirects=False)
    for path in ("/admin/people", "/admin/people/2"):
        response = anon.get(path)
        assert response.status_code == 303 and response.headers["location"] == "/admin/login"
    transcriber, tutor, speaker = fakes
    off = create_app(
        Settings(api_token=TOKEN, data_dir=tmp_path / "off"),
        transcriber=transcriber,
        tutor=tutor,
        speaker=speaker,
    )
    with TestClient(off, follow_redirects=False) as client:
        assert client.get("/admin/people").status_code == 404


def test_the_list_shows_every_person_and_never_what_they_said(app, browser):
    add_people(app)
    response = browser.get("/admin/people")
    assert response.status_code == 200
    html = response.text
    assert "Cara" in html and "Not started" in html  # a person with no sessions
    assert "Ben &lt;b&gt;bold&lt;/b&gt;" in html and "<b>bold</b>" not in html
    for secret in SECRETS:
        assert secret not in html, secret
    assert 'aria-current="page"' in html and "<script" not in html.lower().replace("<style", "")
    assert response.headers["cache-control"] == "no-store"
    assert "default-src 'none'" in response.headers["content-security-policy"]


def test_the_person_page_has_numbers_and_names_but_no_sentences(app, browser):
    add_people(app)
    html = browser.get("/admin/people/2").text
    assert "Past tense" in html and "Mistakes that repeat" in html
    for secret in SECRETS:
        assert secret not in html, secret
    # The feedback a person wrote on purpose is shown, and escaped.
    assert "Show the streak" in html and "&lt;script&gt;" in html
    assert 'alert("x")</script>' not in html
    assert "Great" in html  # the rating as a word
    assert "5 of 5" in html and "Voice, Idea" in html  # the stars and the topics


def test_an_empty_person_and_unknown_ids(app, browser):
    add_people(app)
    cara = browser.get("/admin/people/3")
    assert cara.status_code == 200 and "No feedback yet." in cara.text
    assert "No mistakes recorded yet." in cara.text
    for path in ("/admin/people/999", "/admin/people/abc", "/admin/people/-1"):
        assert browser.get(path).status_code == 404


def test_tabs_ranges_and_sorting_never_fail(app, browser):
    add_people(app)
    for query in (
        "",
        "?range=30",
        "?range=999",
        "?show=look",
        "?show=all&sort=last",
        "?show=all&sort=cost",
        "?sort=nonsense",
    ):
        assert browser.get("/admin/people" + query).status_code == 200, query
    assert "Last 30 days" in browser.get("/admin/people?range=30").text
    assert "Last 14 days" in browser.get("/admin/people?range=999").text
    # Sort links only exist on Everyone.
    assert "Last practice</a>" in browser.get("/admin/people?show=all").text
    assert "Needs a look first" not in browser.get("/admin/people?show=look").text


def test_a_failing_section_does_not_take_the_page_down(app, browser, monkeypatch):
    def broken(*args, **kwargs):
        raise RuntimeError("boom")

    monkeypatch.setattr(admin, "people_context", broken)
    response = browser.get("/admin/people")
    assert response.status_code == 200 and "Could not load this section." in response.text
    monkeypatch.setattr(admin, "person_context", broken)
    assert browser.get("/admin/people/2").status_code == 200


def test_the_dashboard_links_to_people(browser):
    assert 'href="/admin/people"' in browser.get("/admin").text


def test_labels_and_dates():
    assert people_view.label("question_word_order") == "Question word order"
    assert people_view.label("some_new_thing") == "Some new thing"


# --- #262: what Lily plans, kinds and rule reasons only ---


def test_the_person_page_shows_the_plan_by_kind_and_never_the_learner_words(app, browser):
    add_people(app)
    ben = app.state.store.for_user(2)
    assert ben.change_plan("add_step", "PINNED-TOPIC-ZANZIBAR")
    assert ben.change_plan("set_focus", "PINNED-FOCUS-QUASAR")
    html = browser.get("/admin/people/2").text
    assert "plans</h2>" in html and "chosen by the learner" in html
    assert "Topic" in html and "Days since last talk" in html and "Changed" in html
    for secret in ("PINNED-TOPIC-ZANZIBAR", "PINNED-FOCUS-QUASAR", "You asked for it"):
        assert secret not in html, secret


def test_the_plan_shows_the_server_reason_and_the_area(app, browser):
    add_people(app)
    store = app.state.store
    with store._db() as db, db.begin():
        row = db.get(LearningPlanRow, 2)
        if row is None:
            row = LearningPlanRow(user_id=2)
            db.add(row)
        row.priority_json = '{"area": "words", "reason": "I\'m putting new words first this week."}'
    html = browser.get("/admin/people/2").text
    assert "Words" in html and "putting new words first" in html.replace("&#39;", "'")


def test_a_person_with_no_plan_yet_still_has_a_page(app, browser):
    add_people(app)
    html = browser.get("/admin/people/3").text
    assert "No plan yet" in html and "Not decided yet" in html
