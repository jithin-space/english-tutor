"""Up to three suggestions for Home in GET /opening (issue 285)."""

import pytest
from fastapi.testclient import TestClient

from app import situations, suggest

from .test_opening import cut_off
from .test_privacy import make_app, signed_in

CARD_IDS = {s.id for s in situations.load()}


@pytest.fixture
def world(tmp_path, fakes):
    app = make_app(tmp_path, fakes)
    with TestClient(app) as _:
        yield app, fakes[1]


def person(app, name, **profile):
    _, client, _ = signed_in(app, name)
    if profile:
        assert client.put("/me", json=profile).status_code == 200
    return client


def ideas(client):
    return client.get("/opening").json()["suggestions"]


def talk(client, sid, turns=3):
    for _ in range(turns):
        client.post(f"/sessions/{sid}/turns", data={"text": "I want to talk"})


def test_a_new_learner_gets_up_to_three_cards_easy_ones_first(world):
    app, _ = world
    got = ideas(person(app, "Asha"))
    assert len(got) == 3 and all(i["kind"] == "card" for i in got)
    assert [i["situation_id"] for i in got][:2] == ["team-standup", "coffee-order"]
    for i in got:
        assert i["id"] == f"c:{i['situation_id']}" and i["icon"] in suggest.ICONS
        assert 0 < len(i["why"]) <= 40


def test_the_welcome_answers_pick_the_cards(world):
    app, _ = world
    got = ideas(person(app, "Dev", job_domain="Banking and finance", goals="Talk to clients"))
    assert got[0]["situation_id"] == "client-delay" or got[0]["situation_id"] == "bank-call"
    ids = [i["situation_id"] for i in got if i["kind"] == "card"]
    assert "bank-call" in ids and "client-delay" in ids
    assert got[0]["why"] == "Fits your work"


def test_the_learners_goal_is_a_suggestion_that_starts_a_topic(world):
    app, tutor = world
    client = person(app, "Gita", goals="Speak at a conference")
    got = ideas(client)
    goal = next(i for i in got if i["kind"] == "goal")
    assert goal["title"] == "Speak at a conference" and goal["icon"] == "spark"
    started = client.post("/sessions", json={"suggestion_id": goal["id"]}).json()
    assert started["topic"] == "Speak at a conference" and started["suggestion_accepted"] is True
    assert tutor.greets[-1][0] == "Speak at a conference"


def test_an_unfinished_session_comes_first_with_a_clock(world):
    app, _ = world
    client = person(app, "Asha")
    sid = client.post("/sessions", json={"topic": "Client call", "topic_mode": "free"}).json()[
        "session_id"
    ]
    talk(client, sid)
    cut_off(client)
    got = ideas(client)
    assert got[0]["kind"] == "resume" and got[0]["icon"] == "clock"
    assert got[0]["title"] == "Client call" and got[0]["why"] == "You stopped halfway"
    assert len({i["title"] for i in got}) == len(got) <= 3


def test_a_card_done_this_week_is_not_suggested_again(world):
    app, _ = world
    client = person(app, "Asha")
    first = ideas(client)[0]
    sid = client.post("/sessions", json={"suggestion_id": first["id"]}).json()["session_id"]
    talk(client, sid)
    client.post(f"/sessions/{sid}/end")
    again = [i for i in ideas(client) if i["title"] == first["title"]]
    # Never as a new card again: at most as the way back into the same, unfinished session.
    assert all(i["kind"] == "resume" for i in again) and len(again) <= 1


def test_the_first_suggestion_is_the_one_in_suggestion_and_that_field_is_unchanged(world):
    app, _ = world
    client = person(app, "Asha")
    sid = client.post("/sessions", json={"topic": "Trains", "topic_mode": "free"}).json()[
        "session_id"
    ]
    talk(client, sid)
    client.post(f"/sessions/{sid}/end")
    body = client.get("/opening").json()
    assert body["suggestion"]["id"] == body["suggestions"][0]["id"]
    assert body["suggestion"]["title"] == body["suggestions"][0]["title"]


def test_a_card_suggestion_starts_that_card_and_a_missing_card_starts_a_plain_session(world):
    app, tutor = world
    client = person(app, "Asha")
    started = client.post("/sessions", json={"suggestion_id": "c:bank-call"}).json()
    assert started["situation_id"] == "bank-call" and started["suggestion_accepted"] is True
    assert started["topic"] == "Calling the bank"
    gone = client.post("/sessions", json={"suggestion_id": "c:no-such-card"})
    assert gone.status_code == 200 and gone.json()["situation_id"] is None
    assert gone.json()["suggestion_accepted"] is False


def test_reasons_are_short_and_never_repeat_the_learners_words(world):
    app, _ = world
    secret = "ZANZIBAR-SECRET"
    got = ideas(person(app, "Asha", job_domain=f"bank {secret}", interests=[secret]))
    for i in got:
        assert secret not in i["why"] and len(i["why"]) <= 40
    assert suggest.short("A very long reason that goes past the limit by a lot").endswith("…")
    assert len(suggest.short("x" * 100)) <= 40


def test_suggestions_never_cross_between_learners(world):
    app, _ = world
    asha = person(app, "Asha", goals="ASHA-GOAL-PRIVATE", job_domain="banking")
    ben = person(app, "Ben", goals="Order food on trips")
    sid = asha.post("/sessions", json={"topic": "ASHA-TOPIC-PRIVATE", "topic_mode": "free"}).json()[
        "session_id"
    ]
    talk(asha, sid)
    cut_off(asha)
    asha_ideas, ben_ideas = ideas(asha), ideas(ben)
    assert any("ASHA-TOPIC-PRIVATE" in i["title"] for i in asha_ideas)
    for i in ben_ideas:
        assert "ASHA" not in i["title"] and "ASHA" not in i["why"]
    assert not any(i["kind"] in ("resume", "step") for i in ben_ideas)  # no history of his own
    # Ben cannot start Asha's activity either
    asha_id = asha_ideas[0]["id"]
    started = ben.post("/sessions", json={"suggestion_id": asha_id}).json()
    assert started["suggestion_accepted"] is False and started["topic"] is None


def test_the_route_needs_a_sign_in(world):
    app, _ = world
    anon = TestClient(app)
    assert anon.get("/opening").status_code == 401


def finish_session(client, topic):
    sid = client.post("/sessions", json={"topic": topic, "topic_mode": "free"}).json()["session_id"]
    talk(client, sid)
    client.post(f"/sessions/{sid}/end")


def test_every_plan_step_in_the_list_can_be_started_not_only_the_first(world):
    app, tutor = world
    client = person(app, "Asha")
    finish_session(client, "Client call")  # the first session makes the plan
    plan_ids = {s["title"]: f"s{s['id']}" for s in client.get("/plan").json()["steps"]}
    assert len(plan_ids) >= 2
    got = [i for i in ideas(client) if i["kind"] == "step"]
    assert len(got) >= 2
    for idea in got:
        started = client.post("/sessions", json={"suggestion_id": idea["id"]}).json()
        assert started["suggestion_accepted"] is True, idea
        if idea["id"].startswith("s") and started["topic"] is None:
            continue  # a free-chat step has no topic
        assert started["topic"], idea


def test_another_learners_step_id_starts_a_plain_session(world):
    app, _ = world
    asha = person(app, "Asha")
    finish_session(asha, "Client call")
    asha_step = next(i for i in ideas(asha) if i["kind"] == "step")
    ben = person(app, "Ben")
    started = ben.post("/sessions", json={"suggestion_id": asha_step["id"]}).json()
    assert started["suggestion_accepted"] is False and started["topic"] is None


def test_several_goals_show_the_first_with_a_count_and_lily_still_gets_all_of_them(world):
    app, tutor = world
    goals = "Make friends, Learn songs, Garden talk"
    client = person(app, "Gita", goals=goals)
    goal = next(i for i in ideas(client) if i["kind"] == "goal")
    assert goal["title"] == "Make friends +2 more" and goal["why"] == "Your own goal"
    started = client.post("/sessions", json={"suggestion_id": goal["id"]}).json()
    assert started["suggestion_accepted"] is True
    assert tutor.greets[-1][0] == goals  # the talk starts from all the goals
    assert goals in client.get("/me").json()["goals"]  # and the profile Lily reads keeps them


def test_a_long_first_goal_is_cut_at_a_word():
    from app import suggest

    title = suggest.goal_title("Be able to speak with my clients about the quarterly plan, Travel")
    assert title.endswith("… +1 more") and "quarterly" not in title.split("…")[0].split()[-1:]
    first = title.split(" +")[0]
    assert len(first) <= suggest.GOAL_TITLE_MAX and first.rstrip("…").split()[-1] in (
        "Be able to speak with my clients about the quarterly plan".split()
    )


def test_goal_lists_split_on_commas_semicolons_and_lines():
    from app import suggest

    assert suggest.goal_list("A, B;C\n D ,, ") == ["A", "B", "C", "D"]
    assert suggest.goal_title("") == "" and suggest.goal_title(None) == ""
    assert suggest.goal_title("Only one") == "Only one"
