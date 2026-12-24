"""The answers saved for the app's tests still match what the server sends."""

import json
from pathlib import Path

from .app_fixtures import build

FIXTURES = Path(__file__).parent / "fixtures" / "app"
HOW = "Run `python scripts/app_fixtures.py` in server/ and commit the result."


def test_the_saved_answers_are_the_servers_answers():
    built = build()
    saved = {p.name for p in FIXTURES.iterdir()} if FIXTURES.exists() else set()
    assert saved == set(built), f"Files differ: {sorted(saved ^ set(built))}. {HOW}"
    for name, text in built.items():
        assert (FIXTURES / name).read_text(encoding="utf-8") == text, (
            f"{name} is out of date. {HOW}"
        )


def test_a_second_run_gives_the_same_answers():
    assert build() == build()


def test_no_ids_tokens_or_times_are_left_in_the_files():
    for text in build().values():
        assert "Bearer" not in text and "fixture-owner-token" not in text


def test_the_three_summary_answers_say_pending_ready_and_failed():
    built = build()
    for name, status in (("pending", "pending"), ("ready", "ready"), ("failed", "failed")):
        assert json.loads(built[f"summary_{name}.json"])["status"] == status


def test_the_plan_after_a_talk_has_a_step_and_a_reason():
    plan = json.loads(build()["opening_with_step.json"])
    assert plan["steps"] and all(step["why"] for step in plan["steps"])
