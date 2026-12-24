"""Practice of a repeated mistake, inside the talk (#202)."""

import json

import pytest

from app import practice
from app.practice import State
from app.profile import Profile

from .test_plan import review

SPEAK = {"text": "Okay, let's do it"}


def repeat_mistake(client, talks=3, pattern="past_tense"):
    store = client.app.state.store.for_user(1)
    for _ in range(talks):
        sid = store.create_session()
        store.add_turn(sid, "learner", "I go yesterday")
        store.end_session(sid, review(pattern))
    return store


def practice_step(store):
    plan, _ = store.get_plan()
    return next((s for s in plan.steps if s.kind == "mistake_practice"), None)


def begin(client, store):
    """Starts a talk by tapping the practice step; returns the session id."""
    step = practice_step(store)
    started = client.post("/sessions", json={"suggestion_id": f"s{step.id}"})
    assert started.status_code == 200, started.text
    return started.json()["session_id"]


def say(client, sid, text="I went yesterday"):
    r = client.post(f"/sessions/{sid}/turns", data={"text": text})
    assert r.status_code == 200, r.text
    return r.json()


# --- the rules, without a server ---


def run(*results, total=3) -> State:
    state = State("articles", total=total, sentences=[f"s{n}" for n in range(total)])
    for result in ("none", *results):  # the first turn only presents the first sentence
        practice.apply(state, result)
    return state


def test_right_first_try_and_right_second_try_and_a_miss_are_counted():
    state = run("correct", "still_wrong", "correct", "still_wrong", "still_wrong")
    assert (state.first, state.second, state.missed) == (1, 1, 1)
    assert state.done and state.right == 2


def test_unclear_changes_nothing_and_stop_ends_the_practice():
    state = run("unclear", "unclear")
    assert (state.index, state.attempt, state.done) == (0, 1, False)
    practice.apply(state, "stop")
    assert state.done and state.right == 0


def test_a_second_miss_moves_on_and_the_first_miss_gives_one_more_try():
    state = run("still_wrong")
    assert (state.index, state.attempt) == (0, 2)
    practice.apply(state, "still_wrong")
    assert (state.index, state.attempt, state.missed) == (1, 1, 1)


def test_the_note_quotes_the_sentences_and_closes_after_the_last_one():
    state = State("articles", sentences=["A.", "B.", "C."])
    assert '"A."' in practice.note(state) and "practice_result to none" in practice.note(state)
    practice.apply(state, "none")
    assert '"B."' in practice.note(state)  # the next sentence, if the learner got this one
    state.index = 2
    assert "last sentence" in practice.note(state)
    assert practice.load(practice.dump(state)) == state
    assert practice.load("garbage") is None and practice.load(None) is None


def test_gentle_strictness_practises_two_sentences():
    assert practice.sentence_count("gentle") == 2
    assert practice.sentence_count("normal") == practice.sentence_count(None) == 3


# --- the trigger and the plan step ---


def test_a_pattern_seen_in_three_talks_becomes_a_practice_step_and_two_talks_do_not(client):
    store = repeat_mistake(client, talks=2)
    assert practice_step(store) is None
    other = repeat_mistake(client, talks=1)
    step = practice_step(other)
    assert step is not None and step.pattern == "past_tense"
    assert step.title.lower().startswith("practise") and step.why == (
        "A mistake that keeps coming back"
    )


def test_a_fixed_pattern_never_triggers(client):
    store = repeat_mistake(client, talks=3)
    with store._db() as db, db.begin():
        from app.db import ErrorLogRow

        for row in db.query(ErrorLogRow).all():
            row.status = "fixed"
    sid = store.create_session()
    store.add_turn(sid, "learner", "hello")
    store.end_session(sid, review())
    assert practice_step(store) is None


# --- inside the talk ---


def test_the_practice_runs_present_right_wrong_then_right_and_summarises(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    assert practice.load is not None and store.practice_state(sid).sentences == []
    tutor.practice_results = ["none", "correct", "still_wrong", "correct", "correct"]
    say(client, sid, "yes")  # presents sentence 1
    assert tutor.practice_calls == [("past_tense", 3)]
    assert "Practice sentence 1." in tutor.coaching[-1]
    for text in ("one", "two", "again", "three"):
        say(client, sid, text)
    state = store.practice_state(sid)
    assert state.done and (state.first, state.second, state.missed) == (2, 1, 0)
    # The next turns are plain conversation again, and the counts are kept per pattern.
    say(client, sid, "and then")
    assert "practice is running" not in tutor.coaching[-1]
    assert tutor.practice_calls == [("past_tense", 3)]  # made once per talk
    export = client.get("/me/export").json()
    assert export["practice_results"] == [
        {"pattern": "past_tense", "right_first": 2, "right_second": 1, "missed": 0}
    ]


def test_the_results_are_shown_to_lily_as_evidence_and_never_fix_a_mistake(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_results = ["none", "correct", "correct", "correct"]
    for text in ("yes", "a", "b", "c"):
        say(client, sid, text)
    assert "Practice of Past tense: right at the first try 3" in store.learner_notes()
    assert [e.status for e in store.top_errors()] == ["active"]  # practice alone fixes nothing


def test_wrong_twice_moves_on_and_stop_returns_to_the_talk(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_results = ["none", "still_wrong", "still_wrong", "stop"]
    for text in ("yes", "a", "b", "stop"):
        say(client, sid, text)
    state = store.practice_state(sid)
    assert state.done and state.missed == 1 and state.right == 0


def test_unclear_asks_again_and_does_not_count(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_results = ["none", "unclear", "unclear"]
    for text in ("yes", "mmm", "uh"):
        say(client, sid, text)
    state = store.practice_state(sid)
    assert (state.index, state.attempt, state.right, state.missed) == (0, 1, 0, 0)
    assert not state.done


def test_gentle_strictness_makes_two_sentences(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    store.save_profile(Profile(display_name="Asha", strictness="gentle"))
    sid = begin(client, store)
    say(client, sid, "yes")
    assert tutor.practice_calls == [("past_tense", 2)]


def test_if_the_sentences_cannot_be_made_the_talk_goes_on_and_is_not_tried_again(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_fail = True
    assert say(client, sid, "yes")["reply"]  # no error for the learner
    assert store.practice_state(sid).done
    tutor.practice_fail = False
    say(client, sid, "more")
    assert len(tutor.practice_calls) == 1
    assert "practice is running" not in tutor.coaching[-1]


def test_practice_is_once_per_session_and_other_sessions_start_fresh(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    assert store.begin_practice(sid) is False  # already started in this talk
    other = store.create_session()
    assert store.begin_practice(other) is False  # not an offer of a practice step


def test_practice_results_are_erased_with_the_person(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_results = ["none", "correct", "correct", "correct"]
    for text in ("yes", "a", "b", "c"):
        say(client, sid, text)
    root = client.app.state.store
    assert json.dumps(store.export_data()["practice_results"])
    from app.db import PracticeResultRow

    store.erase()
    with root._db() as db:
        assert db.query(PracticeResultRow).count() == 0


@pytest.mark.parametrize("field", ["practice_json"])
def test_the_session_state_holds_only_server_made_sentences(client, fakes, field):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    say(client, sid, "I definitely said SECRET-LEARNER-WORDS yesterday")
    with store._db() as db:
        from app.db import SessionRow

        raw = db.get(SessionRow, sid).practice_json
    assert "SECRET-LEARNER-WORDS" not in raw and "Practice sentence 1." in raw


def test_a_spoken_yes_to_the_offer_starts_the_practice_at_the_next_turn(client, fakes):
    _, tutor, _ = fakes
    store = repeat_mistake(client)
    assert store.change_plan("drop_step", "Team stand-up")  # so the practice step comes first
    sid = client.post("/sessions").json()["session_id"]  # a plain tap: Lily offers the step
    assert store.practice_state(sid) is None
    tutor.action = "start_activity"
    say(client, sid, "yes please")  # the yes: nothing to judge yet
    assert store.practice_state(sid) is not None and tutor.practice_calls == []
    tutor.action = "none"
    say(client, sid, "go on")  # the first practice turn: the sentences are made, sentence 1 said
    assert tutor.practice_calls == [("past_tense", 3)]
    assert "Practice sentence 1." in tutor.coaching[-1]


def test_the_early_stream_runs_the_practice_too(client, fakes):
    from .test_streaming import early

    _, tutor, _ = fakes
    store = repeat_mistake(client)
    sid = begin(client, store)
    tutor.practice_results = ["none", "correct"]
    early(client, sid, text="yes")
    early(client, sid, text="I went yesterday")
    state = store.practice_state(sid)
    assert tutor.practice_calls == [("past_tense", 3)]
    assert (state.first, state.index) == (1, 1)
