"""Weekly totals and return rate for the beta (#239): numbers only."""

from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

import pytest
from fastapi.testclient import TestClient

from app import admin
from app.config import Settings
from app.main import create_app
from app.stats import SessionActivity
from app.store import PersonAccount, PersonSession
from app.weeks import WEEKS, build_weeks, csv_text

from .conftest import TOKEN

UTC_ZONE = ZoneInfo("UTC")
TODAY = date(2026, 12, 24)


def at(day: date) -> datetime:
    return datetime(day.year, day.month, day.day, 10, tzinfo=UTC)


def account(uid: int, joined: date, admin_user=False) -> PersonAccount:
    return PersonAccount(uid, f"P{uid}", admin_user, False, at(joined), None, 3, None, 1, None)


def session(uid: int, day: date) -> PersonSession:
    activity = SessionActivity(started_at=at(day), learner_words=50, fillers=0, restarts=0)
    return PersonSession(uid, activity, at(day))


def test_new_and_active_people_per_week_and_the_team_is_left_out():
    week_start = TODAY - timedelta(days=6)
    accounts = [
        account(1, date(2026, 1, 1), admin_user=True),
        account(2, week_start),
        account(3, week_start + timedelta(days=2)),
        account(4, week_start - timedelta(days=3)),  # the week before
    ]
    sessions = [session(1, TODAY), session(2, TODAY), session(4, TODAY), session(4, TODAY)]
    weeks = build_weeks(accounts, sessions, TODAY, UTC_ZONE)
    assert len(weeks.rows) == WEEKS
    last, before = weeks.rows[-1], weeks.rows[-2]
    assert (last.new_people, last.active_people) == (2, 2)  # persons 2 and 4; admin 1 left out
    assert before.new_people == 1 and before.active_people == 0
    assert last.start == week_start


def test_return_rate_counts_only_weeks_that_are_over():
    joined = TODAY - timedelta(days=20)
    accounts = [account(2, joined), account(3, joined), account(4, TODAY - timedelta(days=3))]
    sessions = [session(2, joined + timedelta(days=8)), session(3, joined + timedelta(days=2))]
    weeks = build_weeks(accounts, sessions, TODAY, UTC_ZONE)
    # Of the two people whose week 1 (days 7 to 13) is over, one came back; person 4 is too new.
    assert weeks.back_after_7 == 50 and weeks.eligible == 2
    cohort = next(r for r in weeks.rows if r.new_people == 2)
    assert cohort.returned == [50, 0, None]  # week 2 is over too, nobody came; week 3 is not
    assert weeks.rows[-1].returned == [None, None, None]


def test_nobody_yet_gives_dashes_not_errors():
    weeks = build_weeks([], [], TODAY, UTC_ZONE)
    assert weeks.back_after_7 is None and all(r.new_people == 0 for r in weeks.rows)
    assert csv_text(weeks).splitlines()[0].startswith("week_start,new_people,active_people")


def test_the_csv_holds_only_numbers_and_dates():
    accounts = [account(2, TODAY - timedelta(days=9))]
    weeks = build_weeks(accounts, [session(2, TODAY)], TODAY, UTC_ZONE)
    for line in csv_text(weeks).splitlines()[1:]:
        assert all(cell.replace("-", "").isdigit() or cell == "" for cell in line.split(","))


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


def test_the_pages_need_the_sign_in_and_show_the_numbers(app):
    out = TestClient(app, base_url="http://localhost", follow_redirects=False)
    for path in ("/admin/weeks", "/admin/weeks.csv"):
        r = out.get(path)
        assert r.status_code == 303 and r.headers["location"] == "/admin/login"
    out.post("/admin/login", data={"token": TOKEN})
    page = out.get("/admin/weeks")
    assert page.status_code == 200 and "Weekly totals" in page.text
    assert "Back after 7 days" in page.text and "Download CSV (numbers only)" in page.text
    csv = out.get("/admin/weeks.csv")
    assert csv.status_code == 200 and csv.headers["content-type"].startswith("text/csv")
    assert "attachment" in csv.headers["content-disposition"]
    assert len(csv.text.splitlines()) == WEEKS + 1
