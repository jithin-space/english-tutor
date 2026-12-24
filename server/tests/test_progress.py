"""The Progress page: measures with minimums, a filler direction, mistakes by state (#194)."""

from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

from fastapi.testclient import TestClient
from sqlalchemy import update

from app.db import ErrorLogRow
from app.progress import MistakeRow, ProgressTurn, compute_progress
from app.stats import SessionActivity

from .test_stats import make_client, practise

TZ = ZoneInfo("UTC")
TODAY = date(2026, 12, 24)


def at(days_ago: int, hour: int = 9) -> datetime:
    day = TODAY - timedelta(days=days_ago)
    return datetime(day.year, day.month, day.day, hour, tzinfo=UTC)


def talk(days_ago, answers=6, words=20, tutor_words=10, sid="s"):
    """The turns of one talk: `answers` learner answers of `words` words each."""
    turns = []
    for _ in range(answers):
        text = " ".join("w" + "x" * (n % words) for n in range(words))  # letters only
        turns.append(ProgressTurn(at(days_ago), "tutor", "x " * tutor_words, tutor_words, sid))
        turns.append(ProgressTurn(at(days_ago), "learner", text, words, sid))
    return turns


def session(days_ago, words=120, fillers=6, minutes=10.0):
    return SessionActivity(at(days_ago), words, fillers, 0, minutes=minutes)


def mistake(pattern="articles", count=1, status="active", returned=False):
    return MistakeRow(
        pattern, count, status, "I go to school.", "I go to the school.", returned, at(1)
    )


def run(sessions=(), turns=(), mistakes=()):
    return compute_progress(list(sessions), list(turns), list(mistakes), TODAY, TZ)


def test_a_new_learner_gets_needs_not_numbers():
    p = run()
    assert p.starting_point is None and p.mistakes == []
    for m in (p.talking_share, p.words_per_answer, p.different_words):
        assert m.value is None and m.previous is None and m.delta is None and m.need
        assert m.series == [None] * 7
    assert p.practice_minutes.value == 0 and p.practice_minutes.need is None
    assert p.fillers.direction is None and "200 words" in p.fillers.need
    assert {u.id: u.unlocked for u in p.unlocks} == {
        "trends": False,
        "fillers": False,
        "mistakes": False,
    }


def test_four_answers_are_not_enough_and_five_are():
    assert run(turns=talk(1, answers=4)).words_per_answer.value is None
    p = run(turns=talk(1, answers=5, words=20, tutor_words=60))
    assert p.words_per_answer.value == 20.0
    assert p.talking_share.value == 25.0  # 100 of 400 words
    assert p.different_words.value == 20.0
    assert p.words_per_answer.series[-2] == 20.0 and p.words_per_answer.series[-1] is None


def test_two_weeks_are_compared_only_when_both_have_a_hundred_words():
    this_week, last_week = talk(1, words=30), talk(9, words=20, sid="t")
    p = run(turns=this_week + last_week)
    assert p.words_per_answer.previous == 20.0 and p.words_per_answer.delta == 10.0
    thin = run(turns=this_week + talk(9, answers=5, words=10, sid="t"))  # 50 words last week
    assert thin.words_per_answer.previous is None and thin.words_per_answer.delta is None
    assert thin.words_per_answer.value == 30.0


def test_the_filler_direction_needs_two_full_weeks_and_never_gives_a_number():
    down = run(sessions=[session(1, 300, 6), session(9, 300, 30)])
    assert down.fillers.direction == "down" and down.fillers.need is None
    up = run(sessions=[session(1, 300, 30), session(9, 300, 6)])
    assert up.fillers.direction == "up"
    steady = run(sessions=[session(1, 300, 15), session(9, 300, 15)])
    assert steady.fillers.direction == "steady"
    assert run(sessions=[session(1, 300, 6), session(9, 100, 30)]).fillers.direction is None
    assert "fillers_per_100" not in down.model_dump_json()


def test_mistakes_need_three_talks_then_show_where_each_stands():
    rows = [
        mistake("articles", 5),
        mistake("prepositions", 2, "fixed"),
        mistake("past_tense", 1, returned=True),
    ]
    assert run(sessions=[session(1), session(2)], mistakes=rows).mistakes == []
    early = run(sessions=[session(1), session(2)], mistakes=rows)
    assert next(u for u in early.unlocks if u.id == "mistakes").need == "1 more talk"
    three = run(sessions=[session(1), session(2), session(3)], mistakes=rows)
    assert [(m.pattern, m.state) for m in three.mistakes] == [
        ("past_tense", "came_back"),
        ("articles", "working"),
        ("prepositions", "fixed"),
    ]
    first = three.mistakes[1]
    assert first.label == "Articles" and first.talks == 5 and first.example and first.fix


def test_the_starting_point_is_the_first_three_talks():
    p = run(sessions=[session(20, 50), session(18, 60), session(16, 70), session(2, 500)])
    assert p.starting_point.since == TODAY - timedelta(days=20)
    assert p.starting_point.talks == 3 and p.starting_point.words == 180


def test_minutes_have_a_week_total_and_a_series():
    p = run(sessions=[session(0, minutes=8), session(3, minutes=12), session(9, minutes=5)])
    assert p.practice_minutes.value == 20.0 and p.practice_minutes.previous == 5.0
    assert p.practice_minutes.series[-1] == 8.0 and p.practice_minutes.series[-4] == 12.0


# --- The route and the stored data --------------------------------------------------------


def test_stats_carries_the_progress_block_and_it_grows_with_practice(tmp_path, fakes):
    now = datetime.now(UTC)
    with make_client(tmp_path, fakes, now) as client:
        empty = client.get("/stats").json()["progress"]
        assert empty["mistakes"] == [] and empty["words_per_answer"]["need"]
        first = practise(client, turns=6)
        client.post(f"/sessions/{first}/end")
        later = client.get("/stats").json()["progress"]
        assert later["words_per_answer"]["value"] == 5.0  # "I go to office today"
        assert later["starting_point"]["talks"] == 1
        assert later["mistakes"] == []  # one talk is too early to call a mistake working


def test_a_fixed_mistake_that_returns_is_marked_came_back(tmp_path, fakes):
    now = datetime.now(UTC)
    with make_client(tmp_path, fakes, now) as client:
        ids = [practise(client, turns=3) for _ in range(3)]
        client.post(f"/sessions/{ids[0]}/end")  # the fake summary reports past_tense each time
        store = client.app.state.store
        with store._db() as db, db.begin():
            db.execute(update(ErrorLogRow).values(status="fixed", sessions_absent=3))
        client.post(f"/sessions/{ids[1]}/end")  # it shows up again
        rows = {m["pattern"]: m for m in client.get("/stats").json()["progress"]["mistakes"]}
        assert rows["past_tense"]["state"] == "came_back"
        assert rows["past_tense"]["example"] == "I go to office"
        assert rows["past_tense"]["label"] == "Past tense"


def test_a_deleted_talk_keeps_its_numbers_in_progress(tmp_path, fakes):
    now = datetime.now(UTC)
    with make_client(tmp_path, fakes, now) as client:
        sid = practise(client, turns=6)
        client.post(f"/sessions/{sid}/end")
        before = client.get("/stats").json()["progress"]
        assert client.delete(f"/conversations/{sid}").status_code == 204
        after = client.get("/stats").json()["progress"]
        assert after["words_per_answer"] == before["words_per_answer"] == after["words_per_answer"]
        assert after["words_per_answer"]["value"] == 5.0  # the count stays, the text is gone


def test_another_persons_words_and_mistakes_never_appear_in_the_progress_block(tmp_path, fakes):
    from .test_accounts import signed_in
    from .test_privacy import make_app

    app = make_app(tmp_path, fakes)
    with TestClient(app):
        _, a, _ = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        for _ in range(3):  # three talks make the mistakes visible to Asha
            sid = a.post("/sessions").json()["session_id"]
            for _ in range(6):
                a.post(f"/sessions/{sid}/turns", data={"text": "I go to office today"})
            a.post(f"/sessions/{sid}/end")
        mine = a.get("/stats").json()["progress"]
        assert mine["mistakes"] and mine["mistakes"][0]["example"] == "I go to office"
        assert mine["words_per_answer"]["value"] == 5.0 and mine["starting_point"]
        theirs = b.get("/stats").json()["progress"]
        assert theirs["mistakes"] == [] and theirs["starting_point"] is None
        assert theirs["words_per_answer"]["value"] is None and theirs["words_per_answer"]["need"]
        assert "office" not in str(theirs)


def test_focus_is_the_top_active_mistake_and_waits_for_three_talks():
    from app.progress import pick_focus

    assert pick_focus([mistake("articles", 5)], talks=2) is None  # too early
    assert pick_focus([], talks=5) is None
    assert pick_focus([mistake("articles", 5, status="fixed")], talks=5) is None  # never fixed
    top = pick_focus([mistake("articles", 3), mistake("past_tense", 6)], talks=5)
    assert top and top.pattern == "past_tense" and top.state == "working"
    assert top.why == "You made this in 6 talks." and top.example and top.fix
    back = pick_focus([mistake("past_tense", 9), mistake("articles", 3, returned=True)], talks=5)
    assert back and back.pattern == "articles" and back.state == "came_back"
    assert back.why == "It came back in 3 talks." and back.title == "Articles"


def test_get_focus_is_empty_for_a_new_learner_and_set_after_three_talks(tmp_path, fakes):
    now = datetime.now(UTC)
    with make_client(tmp_path, fakes, now) as client:
        assert client.get("/focus").json() == {"focus": None}
        for _ in range(3):
            client.post(f"/sessions/{practise(client, turns=3)}/end")
        focus = client.get("/focus").json()["focus"]
        assert focus["pattern"] == "past_tense" and focus["title"] == "Past tense"
        assert focus["example"] == "I go to office" and focus["fix"] == "I went to the office"


def test_the_focus_line_says_one_talk_not_one_talks():
    from app.progress import pick_focus

    one = pick_focus([mistake("articles", 1, returned=True)], talks=5)
    assert one and one.why == "It came back in 1 talk."
