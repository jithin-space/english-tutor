"""Ending in the background and the spoken summary (issues 291, 299)."""

import time
from datetime import UTC, datetime, timedelta

from app import spoken
from app.schemas import ErrorPattern, SessionSummary
from app.tutor import TutorUnavailable


def started(client, text="I go to office"):
    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": text})
    return sid


def wait_for(client, sid, want, tries=50):
    body = {}
    for _ in range(tries):
        body = client.get(f"/sessions/{sid}/summary").json()
        if body["status"] == want:
            return body
        time.sleep(0.05)
    raise AssertionError(body)


def test_end_in_the_background_answers_at_once_and_the_summary_arrives(client):
    sid = started(client)
    ended = client.post(f"/sessions/{sid}/end?background=true")
    assert ended.status_code == 202 and ended.json() == {"status": "pending", "result": None}
    # The talk is closed at once: no more turns.
    assert client.post(f"/sessions/{sid}/turns", data={"text": "hi"}).status_code == 409
    done = wait_for(client, sid, "ready")
    assert done["result"]["session_id"] == sid and done["result"]["summary"] == "Good session."
    assert done["result"]["spoken"][0]["tag"] in spoken.TAGS
    assert wait_for(client, sid, "ready") == done  # fetched again: the same answer


def test_the_plain_end_still_answers_with_the_summary_and_can_be_fetched_later(client):
    sid = started(client)
    ended = client.post(f"/sessions/{sid}/end")
    assert ended.status_code == 200 and ended.json()["spoken"]
    assert client.get(f"/sessions/{sid}/summary").json()["result"] == ended.json()


def test_a_failure_keeps_the_talk_and_try_again_works(client, fakes):
    sid = started(client)
    fakes[1].error = TutorUnavailable("Claude API error: APIConnectionError")
    assert client.post(f"/sessions/{sid}/end?background=true").status_code == 202
    assert wait_for(client, sid, "failed")["result"] is None
    store = client.app.state.store.for_user(1)
    assert store.session_state(sid) == "ended" and store.history(sid)  # saved, with its words
    fakes[1].error = None
    retry = client.post(f"/sessions/{sid}/summary/retry")
    assert retry.status_code == 202 and retry.json()["status"] == "pending"
    assert wait_for(client, sid, "ready")["result"]["summary"] == "Good session."


def test_try_again_is_only_for_a_failed_summary(client):
    sid = started(client)
    assert client.post(f"/sessions/{sid}/summary/retry").status_code == 409  # still open
    client.post(f"/sessions/{sid}/end")
    assert client.post(f"/sessions/{sid}/summary/retry").json()["code"] == "summary_not_failed"


def test_a_summary_pending_for_too_long_counts_as_failed(client, monkeypatch):
    sid = started(client)
    client.app.state.store.for_user(1).begin_end(sid)  # the server restarted: nothing makes it
    assert client.get(f"/sessions/{sid}/summary").json()["status"] == "pending"
    later = datetime.now(UTC) + timedelta(minutes=5)
    monkeypatch.setattr("app.store.utcnow", lambda: later)
    assert client.get(f"/sessions/{sid}/summary").json()["status"] == "failed"


def test_unknown_open_and_foreign_sessions(client):
    assert client.get("/sessions/nope/summary").status_code == 404
    sid = started(client)
    assert client.get(f"/sessions/{sid}/summary").json()["code"] == "session_not_ended"
    assert client.post("/sessions/nope/summary/retry").status_code == 404


def summary(errors=True, focus=True, strengths=("You spoke clearly",), **more):
    return SessionSummary(
        summary="You told a clear story about your week. You used longer sentences too.",
        strengths=list(strengths),
        errors=[ErrorPattern(pattern="articles", example="a", fix="the")] if errors else [],
        focus_next=["Practise the past tense in stories"] if focus else [],
        focus_titles=["Past tense in stories"] if focus else [],
        **more,
    )


def test_the_spoken_lines_cover_all_the_page_in_the_order_it_is_shown():
    lines = spoken.build(
        summary(
            strengths=("You spoke clearly", "Good question words", "Long answers"),
            focus_why=["Stories need the past tense."],
            focus_example=["Yesterday I went to the office."],
        )
    )
    assert [x.tag for x in lines] == [
        "summary.how_it_went",
        "summary.went_well",
        "summary.worth_fixing",
        "summary.next_step",
    ]
    text = [x.text for x in lines]
    # The whole paragraph, not only its first sentence.
    assert text[0] == "You told a clear story about your week. You used longer sentences too."
    assert text[1] == "What went well. You spoke clearly. Good question words. Long answers."
    assert text[2] == "Practise this. You said: a. Better: the."
    assert text[3] == (
        "Next time: Practise the past tense in stories. Stories need the past tense. "
        "For example: Yesterday I went to the office."
    )
    assert [x.action for x in lines] == [None, None, None, "practise_next"]


def test_with_no_mistakes_the_page_says_so_and_still_gives_a_next_step():
    lines = spoken.build(summary(errors=False))
    assert [x.text for x in lines if x.tag == "summary.worth_fixing"] == [
        "No mistakes to fix this time."
    ]
    assert lines[-1].tag == "summary.next_step" and lines[-1].action == "practise_next"


def test_only_the_three_rows_the_page_shows_are_read():
    errors = [ErrorPattern(pattern="articles", example=f"a{n}", fix=f"b{n}") for n in range(5)]
    lines = spoken.build(summary().model_copy(update={"errors": errors}))
    fix = " ".join(x.text for x in lines if x.tag == "summary.worth_fixing")
    assert "a2" in fix and "a3" not in fix


def test_long_text_is_cut_at_sentence_ends_inside_the_limit_of_speak():
    long_summary = " ".join(f"This is sentence number {n} of a long story." for n in range(60))
    lines = spoken.build(summary().model_copy(update={"summary": long_summary}))
    told = [x for x in lines if x.tag == "summary.how_it_went"]
    assert len(told) >= 2
    assert all(len(x.text) <= spoken.LINE_MAX < 700 for x in lines)
    assert all(x.text.endswith(".") for x in told)  # whole sentences
    assert " ".join(x.text for x in told) == long_summary  # nothing lost, same order
    one_long = "word " * 400
    cut = spoken.build(summary().model_copy(update={"summary": one_long}))
    assert all(len(x.text) <= spoken.LINE_MAX for x in cut)
    assert all(
        set(x.text.rstrip("\u2026. ").split()) == {"word"}
        for x in cut
        if x.tag == "summary.how_it_went"
    )  # never mid-word


def test_without_a_focus_the_last_line_points_home_and_never_empty():
    assert spoken.build(summary(focus=False))[-1].action == "go_home"
    bare = SessionSummary(summary="", strengths=[], errors=[], focus_next=[])
    lines = spoken.build(bare)
    assert len(lines) == 1 and lines[0].action == "go_home" and lines[0].text


def test_every_line_has_a_tag_and_action_from_the_fixed_list():
    for case in (summary(), summary(errors=False), summary(focus=False), summary(strengths=())):
        for line in spoken.build(case):
            assert line.tag in spoken.TAGS and line.text and len(line.text) <= spoken.LINE_MAX
            assert line.action is None or line.action in spoken.ACTIONS


def test_a_summary_stays_within_a_fair_share_of_the_daily_reading_limit():
    from app.main import SPEAK_LINES_PER_DAY

    worst = summary(
        strengths=("a",) * 8,
        focus_why=["Why."],
        focus_example=["Example."],
    ).model_copy(update={"errors": [ErrorPattern(pattern="articles", example="a", fix="b")] * 3})
    assert len(spoken.build(worst)) * 10 <= SPEAK_LINES_PER_DAY  # ten summaries a day fit


def test_only_one_run_saves_a_summary(client):
    sid = started(client)
    store = client.app.state.store.for_user(1)
    store.begin_end(sid)
    assert store.claim_summary(sid) is True
    assert store.claim_summary(sid) is False  # the second run stands down
    assert client.get(f"/sessions/{sid}/summary").json()["status"] == "pending"
    store.fail_summary(sid)  # a run that dies while saving is reported as failed
    assert client.get(f"/sessions/{sid}/summary").json()["status"] == "failed"


def test_the_reason_and_example_belong_to_the_focus_that_is_read():
    lines = spoken.build(
        SessionSummary(
            summary="Fine.",
            strengths=[],
            errors=[],
            focus_next=["  ", "Practise articles"],
            focus_why=["Wrong reason.", "Right reason."],
            focus_example=["Wrong example.", "Right example."],
        )
    )
    assert (
        lines[-1].text == "Next time: Practise articles. Right reason. For example: Right example."
    )
