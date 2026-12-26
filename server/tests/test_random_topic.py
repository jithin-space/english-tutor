"""'Lily picks the topic' is a random topic from a list of its own (issue 470)."""

import random

import pytest

from app import situations, topics


def test_the_list_is_valid_and_has_no_situation_card_title():
    listed = topics.load()
    assert len(listed) >= 40 and all(len(t) <= 100 for t in listed)
    cards = {c.title.lower() for c in situations.current()}
    assert not cards & {t.lower() for t in listed}, "a topic is also a card on the Home sheet"


def test_pick_is_random_and_skips_recent_topics_and_cards():
    listed = ("a", "b", "c", "d")
    seen = {topics.pick(["a", "B"], ["c"], listed, random.Random(n)) for n in range(40)}
    assert seen == {"d"}  # a and b are recent (any case), c is a card
    many = {topics.pick([], [], listed, random.Random(n)) for n in range(60)}
    assert many == set(listed)  # it really varies


def test_pick_still_answers_when_every_topic_was_used_lately():
    listed = ("a", "b", "c", "d")
    got = topics.pick(["a", "b", "c", "d"], [], listed, random.Random(1))
    assert got in {"d"}  # only the three latest stay out
    assert topics.pick(["a"], ["a", "b", "c", "d"], listed, random.Random(1)) in listed


def test_random_mode_starts_a_talk_on_a_listed_topic_that_is_not_a_repeat(client):
    listed = set(topics.load())
    first = client.post("/sessions", json={"topic_mode": "random"}).json()
    assert first["topic"] in listed
    chosen = [first["topic"]]
    for _ in range(9):
        started = client.post("/sessions", json={"topic_mode": "random"}).json()
        assert started["topic"] in listed and started["topic"] not in chosen
        chosen.append(started["topic"])
    assert len(set(chosen)) == 10  # ten talks, ten different topics


def test_the_old_tutor_pick_is_unchanged_and_a_card_or_suggestion_wins(client):
    assert client.post("/sessions", json={"topic_mode": "tutor_pick"}).json()["topic"] is None
    assert client.post("/sessions").json()["topic"] is None
    card = situations.current()[0]
    chosen = client.post("/sessions", json={"topic_mode": "random", "situation_id": card.id}).json()
    assert chosen["topic"] == card.title
    typed = client.post("/sessions", json={"topic_mode": "free", "topic": "my cricket club"}).json()
    assert typed["topic"] == "my cricket club"


@pytest.mark.parametrize("mode", ["random", "tutor_pick"])
def test_a_typed_topic_is_ignored_in_these_modes(client, mode):
    body = client.post("/sessions", json={"topic_mode": mode, "topic": "my cricket club"}).json()
    assert body["topic"] != "my cricket club"
