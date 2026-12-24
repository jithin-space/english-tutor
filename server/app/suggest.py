"""Up to three suggestions for Home (issue 285): by rules only, no Claude call, read only.

The order: where Lily would start (resume, or the first plan step), the rest of the plan, then
situation cards that fit the learner's work and goals, then the learner's goal as a topic.
Anything finished or declined in the last week is left out. A new learner has no plan yet, so
the list comes from the welcome answers: cards that match the work and goals, easy ones first.

The learner's own words (goals, job, interests) are only compared with fixed keyword lists and
never put into a reason. The one place they come back is the goal suggestion's title, which
shows the learner their own goal."""

import re
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import TYPE_CHECKING, Literal

from .opening import Opening
from .situations import Situation

if TYPE_CHECKING:
    from .store import Store

MAX_SUGGESTIONS = 3
REASON_MAX = 40
RECENT_DAYS = 7
CARD_PREFIX = "c:"
GOAL_ID = "goal"
ICONS = ("brief", "people", "spark", "clock", "bank", "sun", "book", "plane", "coffee", "chat")
# Which drawing a card gets, from the card's own icon key.
CARD_ICONS = {
    "standup": "people",
    "interview": "brief",
    "client": "brief",
    "bank": "bank",
    "coffee": "coffee",
    "airport": "plane",
}
STEP_ICONS = {
    "roleplay": "people",
    "mistake_practice": "book",
    "words": "spark",
    "tone": "chat",
    "free_chat": "chat",
    "topic": "spark",
}
# What in the learner's words points at a card's tag. Whole words only.
KEYWORDS: dict[str, tuple[str, ...]] = {
    "work": ("work", "office", "team", "meeting", "meetings", "manager", "company", "business"),
    "career": ("career", "job", "jobs", "interview", "interviews", "promotion", "hiring"),
    "client": ("client", "clients", "customer", "customers", "sales", "support", "service"),
    "money": ("bank", "banking", "finance", "financial", "money", "accounting", "loan"),
    "travel": ("travel", "trip", "trips", "airport", "flight", "flights", "abroad", "visa"),
    "daily": ("daily", "shop", "shopping", "cafe", "coffee", "restaurant", "everyday"),
}
REASON_FOR_TAG = {
    "work": "Fits your work",
    "career": "Fits your career goal",
    "client": "Fits your work",
    "money": "Fits your work",
    "travel": "Good for travelling",
    "daily": "An everyday situation",
}


@dataclass(frozen=True)
class Suggestion:
    id: str
    title: str
    why: str
    icon: str
    kind: Literal["resume", "step", "card", "goal"]
    situation_id: str | None = None


def short(text: str, limit: int = REASON_MAX) -> str:
    text = " ".join(text.split())
    if len(text) <= limit:
        return text
    cut = text[: limit - 1].rsplit(" ", 1)[0] or text[: limit - 1]
    return cut.rstrip(" ,.;:") + "…"


GOAL_TITLE_MAX = 40


def goal_list(goals: str | None) -> list[str]:
    """The learner's goals as typed in the welcome step, one per comma, semicolon or line."""
    parts = re.split(r"[,;\n]", goals or "")
    return [" ".join(part.split()) for part in parts if part.strip()]


def goal_title(goals: str | None) -> str:
    """The card title for the learner's goals: the first goal only, then "+2 more" when there are
    more. A long first goal is cut at a word, never in the middle of one."""
    found = goal_list(goals)
    if not found:
        return ""
    first = short(found[0], GOAL_TITLE_MAX)
    return f"{first} +{len(found) - 1} more" if len(found) > 1 else first


def _words(*texts: str | None) -> set[str]:
    return set(re.findall(r"[a-z]+", " ".join(t or "" for t in texts).lower()))


def card_score(card: Situation, words: set[str]) -> tuple[int, str | None]:
    """How many of the card's tags the learner's words point at, and the first tag that did."""
    hits = [tag for tag in card.tags if words & set(KEYWORDS.get(tag, ()))]
    return len(hits), hits[0] if hits else None


def _step_icon(kind: str, why: str) -> str:
    if kind == "topic" and ("mistake" in why.lower() or "focus" in why.lower()):
        return "book"
    return STEP_ICONS.get(kind, "spark")


def compute_suggestions(
    store: "Store",
    opening: Opening,
    cards: tuple[Situation, ...],
    day_start: datetime,
) -> list[Suggestion]:
    plan, _ = store.get_plan()
    profile = store.get_profile()
    recent = {
        a.name.lower() for a in store.activities_since(day_start - timedelta(days=RECENT_DAYS))
    }
    found: list[Suggestion] = []
    seen: set[str] = set()

    def add(item: Suggestion) -> None:
        key = item.title.lower()
        if key in seen or key in recent and item.kind != "resume":
            return
        seen.add(key)
        found.append(item)

    offer = opening.offer
    if offer is not None:
        if offer.kind == "resume":
            add(Suggestion(offer.ref, offer.title, short(offer.why), "clock", "resume"))
        else:
            add(
                Suggestion(
                    offer.ref,
                    offer.title,
                    short(offer.why),
                    _step_icon(offer.type, offer.why),
                    "step",
                )
            )
    for step in plan.steps:
        add(
            Suggestion(
                f"s{step.id}", step.title, short(step.why), _step_icon(step.kind, step.why), "step"
            )
        )

    new_learner = not plan.steps and plan.focus_skill is None and offer is None
    words = _words(profile.goals, profile.job_domain, " ".join(profile.interests))
    ranked = []
    for index, card in enumerate(cards):
        score, tag = card_score(card, words)
        easy_first = 0 if (new_learner and card.easy) else 1
        ranked.append((-score, easy_first, index, card, tag))
    fitting: list[Suggestion] = []
    others: list[Suggestion] = []
    for score, _, _, card, tag in sorted(ranked, key=lambda r: r[:3]):
        why = REASON_FOR_TAG[tag] if tag else ("Easy to start" if card.easy else "A real situation")
        item = Suggestion(
            f"{CARD_PREFIX}{card.id}",
            card.title,
            short(why),
            CARD_ICONS.get(card.icon, "spark"),
            "card",
            situation_id=card.id,
        )
        (fitting if score else others).append(item)
    for item in fitting:
        add(item)
    if profile.goals:  # the learner's own goal comes before cards that do not fit them
        add(Suggestion(GOAL_ID, goal_title(profile.goals), "Your own goal", "spark", "goal"))
    for item in others:
        add(item)
    return found[:MAX_SUGGESTIONS]
