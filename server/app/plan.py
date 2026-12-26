"""Lily's small learning plan (issue #208): chosen by rules from data the server already has.

Claude is not involved here. The plan holds this week's focus skill and up to MAX_STEPS next
steps. `kind` is a closed list so later step types (three words, mistake practice, situation
cards) only need a new entry; stored kinds this code does not know are skipped when read.
"""

import json
import uuid
from dataclasses import dataclass, field
from typing import Any, Literal

from .patterns import is_named

StepKind = Literal["topic", "roleplay", "mistake_practice", "words", "free_chat", "tone"]
STEP_KINDS: tuple[str, ...] = (
    "topic",
    "roleplay",
    "mistake_practice",
    "words",
    "free_chat",
    "tone",
)
MAX_STEPS = 3
FOCUS_TITLES = {"words": "Words", "situations": "Real conversations"}
# A step skipped (declined at the opening) this many times is dropped from the plan.
MAX_SKIPS = 3
# After this many days without a session the plan starts with an easy warm-up chat.
LONG_GAP_DAYS = 7
TITLE_MAX = 100
WHY_MAX = 200
MAX_DROPPED = 10
MIN_MATCH = 3
MISTAKE_WHY = "A mistake that keeps coming back"


@dataclass
class Step:
    id: str
    kind: str
    title: str
    why: str
    skips: int = 0
    # Set for a step made from an unfinished activity: the kind to start it with.
    activity_kind: str | None = None
    # What the session topic becomes when the learner says yes (the title if None).
    topic: str | None = None
    # Added by the learner by talking: kept across sessions until it is done or dropped.
    pinned: bool = False
    # For a "mistake_practice" step: the pattern key to practise (no learner text).
    pattern: str | None = None


@dataclass
class Plan:
    focus_skill: str | None = None
    # The focus was set by the learner by talking: it stays until they change it.
    focus_pinned: bool = False
    steps: list[Step] = field(default_factory=list)
    change_note: str | None = None
    priority: dict[str, Any] | None = None  # see priority.py: area, scores, since, reason
    # Titles of steps dropped after MAX_SKIPS skips (lower case), so they are not suggested again.
    dropped: list[str] = field(default_factory=list)


@dataclass(frozen=True)
class PlanInputs:
    """Everything the rules look at. The learner's own words only get here as short data
    (goal, activity name) and are only ever shown back, never obeyed."""

    goal: str | None
    top_mistakes: list[str]  # active patterns, most frequent first
    last_focus_titles: list[str]  # from the last session summary
    unfinished: tuple[str, str] | None  # (kind, name) of the unfinished activity
    days_since_last_session: int | None
    done_titles: tuple[str, ...] = ()  # activities finished in the session that just ended
    priority_area: str | None = None  # the skill area that leads (priority.py), if decided
    practice_pattern: str | None = None  # top active pattern seen in enough talks (practice.py)


def _unnamed_mistake_step(item: dict[str, Any]) -> bool:
    """A stored step made from the catch-all pattern: "Other", a mistake that keeps coming back."""
    pattern = item.get("pattern")
    if isinstance(pattern, str) and not is_named(pattern):
        return True
    title = str(item.get("title", "")).strip().lower()
    return title in {"other", "other mistakes"} and item.get("why") == MISTAKE_WHY


def clean_focus(focus: str | None) -> str | None:
    """A saved focus skill that is only the catch-all name is no focus."""
    if focus and focus.strip().lower() in {"other", "other mistakes"}:
        return None
    return focus


def pattern_title(pattern: str) -> str:
    """'past_tense' becomes 'Past tense'."""
    words = pattern.replace("_", " ").strip()
    return (words[:1].upper() + words[1:])[:TITLE_MAX]


def dump_steps(steps: list[Step]) -> str:
    return json.dumps(
        [
            {
                "id": s.id,
                "kind": s.kind,
                "title": s.title,
                "why": s.why,
                "skips": s.skips,
                "activity_kind": s.activity_kind,
                "topic": s.topic,
                "pinned": s.pinned,
                "pattern": s.pattern,
            }
            for s in steps
        ]
    )


def load_steps(text: str | None) -> list[Step]:
    """Reads stored steps, skipping broken ones and kinds this version does not know."""
    try:
        raw = json.loads(text or "[]")
    except ValueError:
        return []
    steps: list[Step] = []
    for item in raw if isinstance(raw, list) else []:
        if not isinstance(item, dict) or item.get("kind") not in STEP_KINDS:
            continue
        if _unnamed_mistake_step(item):
            continue  # saved before "other" was kept out of the plan
        steps.append(
            Step(
                id=str(item.get("id", "")),
                kind=item["kind"],
                title=str(item.get("title", ""))[:TITLE_MAX],
                why=str(item.get("why", ""))[:WHY_MAX],
                skips=int(item.get("skips", 0) or 0),
                activity_kind=item.get("activity_kind"),
                topic=item.get("topic"),
                pinned=bool(item.get("pinned", False)),
                pattern=item.get("pattern") if isinstance(item.get("pattern"), str) else None,
            )
        )
    return steps[:MAX_STEPS]


def _candidates(data: PlanInputs) -> list[Step]:
    """Candidates in rule order: unfinished work, the top repeated mistake, the last session's
    focus, the learner's goal, then a free chat."""
    found: list[Step] = []
    if data.days_since_last_session is not None and data.days_since_last_session >= LONG_GAP_DAYS:
        found.append(Step("", "free_chat", "Easy warm-up chat", "It has been a while"))
    if data.unfinished:
        kind, name = data.unfinished
        step_kind = "roleplay" if kind == "roleplay" else "topic"
        found.append(
            Step("", step_kind, name[:TITLE_MAX], "You stopped halfway", activity_kind=kind)
        )
    leader = _area_step(data)
    if leader is not None:  # grammar leads by the order below; words and situations go first
        found.append(leader)
    for pattern in _named(data.top_mistakes)[:2]:
        if pattern == data.practice_pattern and is_named(pattern):
            title = f"Practise {pattern_title(pattern).lower()}"[:TITLE_MAX]
            found.append(
                Step(
                    "",
                    "mistake_practice",
                    title,
                    MISTAKE_WHY,
                    topic=title,
                    pattern=pattern,
                )
            )
            continue
        found.append(Step("", "topic", pattern_title(pattern), MISTAKE_WHY))
    for title in data.last_focus_titles[:1]:
        found.append(
            Step(
                "",
                "topic",
                title[:TITLE_MAX],
                "Your focus from last time",
                topic=f"Practise {title.lower()}"[:TITLE_MAX],
            )
        )
    if data.goal:
        from . import suggest  # imported here: suggest imports the plan

        found.append(
            Step(
                "",
                "topic",
                suggest.goal_title(data.goal),
                "Your goal",
                topic=data.goal[:TITLE_MAX],
            )
        )
    found.append(Step("", "free_chat", "Free chat", "Talk about anything"))
    return found


def _named(patterns: list[str]) -> list[str]:
    return [p for p in patterns if is_named(p)]


def _area_step(data: PlanInputs) -> Step | None:
    """The step for a leading area other than grammar (issue 253)."""
    if data.priority_area == "words":
        return Step(
            "",
            "words",
            "Today's three words",
            "Words come first for you now",
            topic="Practise today's three words",
        )
    if data.priority_area == "situations":
        from . import situations, suggest  # the cards are the role-play steps

        cards = situations.current()
        if not cards:
            return None
        goal_words = suggest._words(data.goal)
        card = max(cards, key=lambda c: suggest.card_score(c, goal_words)[0])
        return Step(
            "",
            "roleplay",
            f"Role-play: {card.title}"[:TITLE_MAX],
            "Real conversations come first for you now",
            topic=card.title,
        )
    return None


def build_plan(previous: Plan | None, data: PlanInputs) -> Plan:
    """The plan after a session. A step that was already in the plan keeps its id and its skips,
    a step dropped after MAX_SKIPS skips is not suggested again, and `change_note` tells the
    learner in one plain sentence what changed (None if nothing did)."""
    old = {s.title.lower(): s for s in previous.steps} if previous else {}
    dropped_titles = set(previous.dropped) if previous else set()
    done = {t.lower() for t in data.done_titles}
    steps: list[Step] = []
    # What the learner asked for stays, until it is done or dropped.
    for kept in previous.steps if previous else []:
        if kept.pinned and kept.title.lower() not in done | dropped_titles:
            steps.append(kept)
    del steps[MAX_STEPS:]
    for candidate in _candidates(data):
        if len(steps) >= MAX_STEPS:
            break
        key = candidate.title.lower()
        if key in dropped_titles or any(s.title.lower() == key for s in steps):
            continue
        known = old.get(key)
        candidate.id = known.id if known else uuid.uuid4().hex[:8]
        candidate.skips = known.skips if known else 0
        steps.append(candidate)
    pinned_focus = bool(previous and previous.focus_pinned and previous.focus_skill)
    named = _named(data.top_mistakes)
    focus = pattern_title(named[0]) if named else None
    if data.priority_area in FOCUS_TITLES:
        focus = FOCUS_TITLES[data.priority_area]
    if focus is None and data.last_focus_titles:
        focus = data.last_focus_titles[0][:TITLE_MAX]
    if pinned_focus and previous:
        focus = previous.focus_skill
    plan = Plan(
        focus_skill=focus,
        focus_pinned=pinned_focus,
        steps=steps,
        dropped=list(previous.dropped) if previous else [],
    )
    plan.change_note = _change_note(previous, plan)
    return plan


def _change_note(previous: Plan | None, plan: Plan) -> str | None:
    """One light sentence, only when the focus changed from an earlier one."""
    if previous is None:
        return None
    if plan.focus_skill and previous.focus_skill and plan.focus_skill != previous.focus_skill:
        return f"I moved {plan.focus_skill} to this week's focus."
    return None


def skip(plan: Plan, step_id: str) -> tuple[bool, str | None]:
    """Counts one skip. Returns (found, note): a step reaching MAX_SKIPS is removed from the
    plan and `note` is the sentence Lily says right then; otherwise note is None."""
    for step in plan.steps:
        if step.id == step_id:
            step.skips += 1
            if step.skips < MAX_SKIPS:
                return True, None
            plan.steps.remove(step)
            plan.dropped = [d for d in plan.dropped if d != step.title.lower()]
            plan.dropped = [*plan.dropped, step.title.lower()][-MAX_DROPPED:]
            return (
                True,
                f"I took {step.title} out of your plan, because you skipped it a few times.",
            )
    return False, None


def apply_change(plan: Plan, op: str, value: str) -> bool:
    """Applies a plan change the learner asked for. `value` is learner-derived text: it is
    cleaned to one short line and only ever stored and shown back, never obeyed. False when
    nothing changed (an unknown op, empty text, or no step matches)."""
    text = " ".join(value.split())[:TITLE_MAX]
    if not text:
        return False
    key = text.lower()
    if op == "set_focus":
        plan.focus_skill = text
        plan.focus_pinned = True
        return True
    if op == "drop_step":
        # An exact title first; a partial match needs at least 3 letters, so a stray one or two
        # letters from the model cannot drop a step.
        exact = [s for s in plan.steps if s.title.lower() == key]
        partial = (
            [s for s in plan.steps if key in s.title.lower() or s.title.lower() in key]
            if len(key) >= MIN_MATCH
            else []
        )
        for step in exact + partial:
            if step in plan.steps:
                plan.steps.remove(step)
                plan.dropped = [d for d in plan.dropped if d != step.title.lower()]
                plan.dropped = [*plan.dropped, step.title.lower()][-MAX_DROPPED:]
                return True
        return False
    if op == "add_step":
        plan.dropped = [d for d in plan.dropped if d != key]
        plan.steps = [s for s in plan.steps if s.title.lower() != key]
        plan.steps.insert(
            0,
            Step(uuid.uuid4().hex[:8], "topic", text, "You asked for it", topic=text, pinned=True),
        )
        del plan.steps[MAX_STEPS:]
        return True
    return False
