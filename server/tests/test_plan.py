"""Lily's plan (issue #208): rules, update on end, skips, privacy."""

from datetime import timedelta

from fastapi.testclient import TestClient

from app.db import ActivityRow, SessionRow, utcnow
from app.plan import MAX_SKIPS, MAX_STEPS, Plan, PlanInputs, build_plan, load_steps
from app.profile import Profile
from app.schemas import ErrorPattern, SessionReview
from app.store import Store

from .test_activities import talk
from .test_privacy import make_app, signed_in


def inputs(**kw) -> PlanInputs:
    base = dict(
        goal=None,
        top_mistakes=[],
        last_focus_titles=[],
        unfinished=None,
        days_since_last_session=None,
    )
    return PlanInputs(**{**base, **kw})


def review(*patterns: str, focus: str = "Past tense") -> SessionReview:
    return SessionReview(
        summary="ok",
        strengths=[],
        errors=[ErrorPattern(pattern=p, example="e", fix="f") for p in patterns],
        focus_next=[focus],
        focus_titles=[focus],
        profile_updates=[],
    )


def titles(plan: Plan) -> list[str]:
    return [s.title for s in plan.steps]


def test_rule_order_is_unfinished_then_mistake_then_focus_then_goal():
    plan = build_plan(
        None,
        inputs(
            goal="client calls",
            top_mistakes=["articles", "past_tense"],
            last_focus_titles=["Phrasal verbs"],
            unfinished=("roleplay", "Client call"),
        ),
    )
    assert titles(plan) == ["Client call", "Articles", "Past tense"]
    assert plan.steps[0].kind == "roleplay" and len(plan.steps) <= MAX_STEPS
    assert plan.focus_skill == "Articles"


def test_goal_and_free_chat_fill_an_empty_plan():
    plan = build_plan(None, inputs(goal="client calls"))
    assert titles(plan) == ["Your goal: client calls", "Free chat"]
    assert plan.focus_skill is None


def test_a_long_gap_starts_with_an_easy_chat():
    plan = build_plan(None, inputs(top_mistakes=["articles"], days_since_last_session=9))
    assert titles(plan)[0] == "Easy warm-up chat"


def test_a_step_keeps_its_id_and_a_focus_change_is_told_in_one_sentence():
    first = build_plan(None, inputs(top_mistakes=["articles"]))
    assert first.change_note is None
    second = build_plan(first, inputs(top_mistakes=["articles"]))
    assert second.steps[0].id == first.steps[0].id and second.change_note is None
    third = build_plan(second, inputs(top_mistakes=["past_tense", "articles"]))
    assert third.change_note == "I moved Past tense to this week's focus."


def test_three_skips_drop_a_step_and_it_stays_out(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    sid = store.create_session()
    store.add_turn(sid, "learner", "hello")
    store.end_session(sid, review("articles"))
    plan, _ = store.get_plan()
    target = plan.steps[0]
    notes = [store.skip_plan_step(target.id) for _ in range(MAX_SKIPS)]
    assert notes[0] == (True, None) and notes[1] == (True, None)
    assert notes[2][0] and "Articles" in (notes[2][1] or "")
    assert target.title not in titles(store.get_plan()[0])
    assert store.skip_plan_step("nope") == (False, None)
    sid = store.create_session()
    store.add_turn(sid, "learner", "hello again")
    store.end_session(sid, review("articles"))  # the same mistake again: not suggested
    assert "Articles" not in titles(store.get_plan()[0])


def test_the_plan_updates_when_a_session_ends_and_uses_the_unfinished_activity(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    store.save_profile(Profile(display_name="Asha", goals="interviews"))
    cut = store.create_session(topic="Client call", kind="roleplay")
    talk(store, cut, 3)
    with store._db() as db, db.begin():  # the app was closed: no End session
        for row in db.query(ActivityRow).filter_by(session_id=cut, state="open"):
            store._settle_activity(db, row, finished=False)
    sid = store.create_session()
    talk(store, sid, 3)
    store.end_session(sid, review("articles"))
    plan, updated = store.get_plan()
    assert updated is not None
    assert titles(plan) == ["Client call", "Articles", "Past tense"]
    assert plan.steps[0].why == "You stopped halfway"


def test_unknown_stored_kinds_are_skipped():
    text = (
        '[{"id":"a","kind":"hologram","title":"x","why":"y"},'
        '{"id":"b","kind":"words","title":"t","why":"w"}]'
    )
    assert [s.kind for s in load_steps(text)] == ["words"]
    assert load_steps("not json") == []


def test_a_long_gap_is_measured_from_the_last_other_session(tmp_path):
    store = Store.for_data_dir(tmp_path).for_user(1)
    old = store.create_session()
    store.add_turn(old, "learner", "hi")
    store.end_session(old, review("articles"))
    with store._db() as db, db.begin():
        db.get(SessionRow, old).ended_at = utcnow() - timedelta(days=10)  # type: ignore[union-attr]
    sid = store.create_session()
    store.add_turn(sid, "learner", "hi again")
    store.end_session(sid, review("articles"))
    assert titles(store.get_plan()[0])[0] == "Easy warm-up chat"


def test_get_plan_route_export_and_another_user(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        _, a, _ = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        assert a.get("/plan").json()["steps"] == []  # nothing yet
        sid = a.post("/sessions").json()["session_id"]
        a.post(f"/sessions/{sid}/turns", data={"text": "I go to office yesterday"})
        assert a.post(f"/sessions/{sid}/end").status_code == 200
        body = a.get("/plan").json()
        assert body["steps"] and body["updated_at"] and all(s["id"] for s in body["steps"])
        assert a.get("/me/export").json()["plan"]["steps"]
        assert b.get("/plan").json()["steps"] == []
        assert b.get("/me/export").json()["plan"]["steps"] == []


def test_the_dropped_list_keeps_the_newest_titles_in_order():
    plan = Plan()
    for n in range(12):
        plan.steps = [build_plan(None, inputs(top_mistakes=[f"p{n:02d}"])).steps[0]]
        skip_until_dropped(plan)
    assert len(plan.dropped) == 10 and plan.dropped[-1] == "p11"
    assert plan.dropped[0] == "p02"


def skip_until_dropped(plan: Plan) -> None:
    from app.plan import skip

    for _ in range(MAX_SKIPS):
        skip(plan, plan.steps[0].id)


def test_pinned_steps_and_candidates_never_make_more_than_three():
    from app.plan import Step

    pinned = [
        Step(str(n), "topic", f"Asked {n}", "You asked for it", pinned=True) for n in range(4)
    ]
    previous = Plan(steps=pinned[:3])
    plan = build_plan(previous, inputs(top_mistakes=["articles", "past_tense"], goal="calls"))
    assert [s.title for s in plan.steps] == ["Asked 0", "Asked 1", "Asked 2"]
    two = build_plan(Plan(steps=pinned[:2]), inputs(top_mistakes=["articles", "past_tense"]))
    assert [s.title for s in two.steps] == ["Asked 0", "Asked 1", "Articles"]
    over = build_plan(Plan(steps=pinned), inputs())  # more pinned than the cap
    assert len(over.steps) == MAX_STEPS


def test_the_plan_marks_what_was_finished_today_and_shortens_the_reason(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        uid, a, _ = signed_in(app, "Asha")
        _, b, _ = signed_in(app, "Ben")
        sid = a.post("/sessions").json()["session_id"]
        a.post(f"/sessions/{sid}/turns", data={"text": "I go to office yesterday"})
        a.post(f"/sessions/{sid}/end")
        steps = a.get("/plan").json()["steps"]
        assert steps and not any(s["done_today"] for s in steps)
        assert a.get("/plan").json()["done_today"] == 0
        store = app.state.store.for_user(uid)
        now = utcnow()
        with store._db() as db, db.begin():
            db.add(
                ActivityRow(
                    user_id=uid,
                    kind="topic",
                    name=steps[0]["title"].upper(),  # the match ignores case
                    state="finished",
                    created_at=now,
                    updated_at=now,
                )
            )
            db.add(
                ActivityRow(
                    user_id=uid,
                    kind="topic",
                    name="Declined one",
                    state="declined",
                    created_at=now,
                    updated_at=now,
                )
            )
        body = a.get("/plan").json()
        assert body["done_today"] == 1  # a declined talk is not done
        assert [s["done_today"] for s in body["steps"]][0] is True
        assert all(len(s["why"]) <= 120 for s in body["steps"])
        assert b.get("/plan").json()["done_today"] == 0  # another person's ticks are not shared
