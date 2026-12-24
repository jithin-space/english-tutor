"""Lily sets the priority per learner (issue 253): rules, hysteresis and the plan."""

from datetime import UTC, datetime, timedelta

from app import priority as p
from app.plan import Plan, PlanInputs, build_plan

NOW = datetime(2026, 12, 24, 9, tzinfo=UTC)


def sig(sessions=5, patterns=0, given=0, said=0, cards=3):
    return p.Signals(sessions, patterns, given, said, cards)


def test_too_few_talks_keep_the_old_order():
    assert p.decide(sig(sessions=2, patterns=3), p.State(), NOW) is None


def test_scores_are_zero_to_three_and_a_missing_signal_gets_no_vote():
    assert p.scores(sig(patterns=5, given=6, said=0, cards=0)) == {
        "grammar": 3,
        "words": 3,
        "situations": 2,
    }
    assert p.scores(sig(patterns=0, given=2, said=0, cards=2))["words"] is None  # too few given
    assert p.scores(sig(given=6, said=6))["words"] == 0
    assert p.scores(sig(given=6, said=3))["words"] == 2


def test_strong_vocabulary_puts_grammar_first_and_strong_grammar_puts_words_first():
    strong_words = p.decide(sig(patterns=3, given=6, said=6), p.State(), NOW)
    assert strong_words and strong_words.state.area == "grammar"
    strong_grammar = p.decide(sig(patterns=0, given=6, said=1, cards=3), p.State(), NOW)
    assert strong_grammar and strong_grammar.state.area == "words"


def test_a_one_session_blip_does_not_change_the_lead_but_two_do():
    start = p.State("grammar", None, 0, NOW - timedelta(days=1))
    blip = p.decide(sig(patterns=1, given=6, said=0), start, NOW)
    assert blip and blip.state.area == "grammar" and blip.state.challenger == "words"
    assert blip.reason is None
    again = p.decide(sig(patterns=1, given=6, said=0), blip.state, NOW)
    assert again and again.state.area == "words"
    assert again.reason == "I'm putting new words first this week."


def test_a_blip_that_goes_away_resets_the_count():
    start = p.State("grammar", "words", 1, NOW - timedelta(days=1))
    back = p.decide(sig(patterns=3, given=6, said=6), start, NOW)
    assert back and back.state.challenger is None and back.state.area == "grammar"


def test_a_lead_that_holds_for_a_week_changes_at_once():
    old = p.State("grammar", None, 0, NOW - timedelta(days=8))
    held = p.decide(sig(patterns=1, given=6, said=0), old, NOW)
    assert held and held.state.area == "words"


def test_a_tie_keeps_the_current_lead():
    held = p.decide(sig(patterns=2, given=6, said=3, cards=1), p.State("words"), NOW)
    assert held and held.state.area == "words"  # grammar 2, words 2: no flip-flop


def test_the_grammar_reason_depends_on_the_words():
    old = p.State("words", "grammar", 1, NOW - timedelta(days=1))
    good = p.decide(sig(patterns=3, given=6, said=6), old, NOW)
    assert (
        good and good.reason == "I moved grammar to the front, because your words are going well."
    )
    other = p.decide(sig(patterns=3, given=6, said=4), old, NOW)
    assert other and "mistakes keep coming back" in (other.reason or "")


def inputs(area):
    return PlanInputs(
        goal="talk to customers",
        top_mistakes=["articles"],
        last_focus_titles=[],
        unfinished=None,
        days_since_last_session=1,
        priority_area=area,
    )


def test_the_leading_area_goes_first_in_the_plan_and_sets_the_focus():
    words = build_plan(None, inputs("words"))
    assert words.steps[0].kind == "words" and words.focus_skill == "Words"
    talks = build_plan(None, inputs("situations"))
    assert talks.steps[0].kind == "roleplay" and talks.focus_skill == "Real conversations"
    grammar = build_plan(None, inputs("grammar"))
    assert grammar.steps[0].title == "Articles" and grammar.focus_skill == "Articles"


def test_what_the_learner_pinned_and_unfinished_work_stay_above_the_scores():
    pinned = Plan(focus_skill="Phrasal verbs", focus_pinned=True)
    assert build_plan(pinned, inputs("words")).focus_skill == "Phrasal verbs"
    data = PlanInputs(
        goal=None,
        top_mistakes=[],
        last_focus_titles=[],
        unfinished=("topic", "Travel"),
        days_since_last_session=1,
        priority_area="words",
    )
    assert build_plan(None, data).steps[0].title == "Travel"


def finish(client):
    sid = client.post("/sessions").json()["session_id"]
    client.post(f"/sessions/{sid}/turns", data={"text": "I go to office"})
    client.post(f"/sessions/{sid}/end")


def test_the_plan_follows_the_priority_after_three_talks_and_it_is_exported(client):
    for _ in range(2):
        finish(client)
    assert client.get("/plan").json()["focus_skill"] == "Past tense"  # too early: the old order
    finish(client)
    plan = client.get("/plan").json()
    # Three words were given and none said, one mistake repeats, no situation talks: words lead.
    assert plan["focus_skill"] == "Words"
    assert plan["steps"][0]["kind"] == "words"
    saved = client.get("/me/export").json()["plan"]["priority"]
    assert saved["area"] == "words" and saved["scores"] == {
        "grammar": 1,
        "words": 3,
        "situations": 2,
    }
    assert "I go to office" not in str(saved)  # numbers and area names only
