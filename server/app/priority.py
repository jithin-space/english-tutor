"""Which skill area Lily puts first for one learner (issue 253).

There is no fixed order: each area (grammar, words, real conversations) gets a need score from
0 (strong or improving) to 3 (weak, not improving) from what the learner did lately, and the
area with the highest need leads the plan. Rules only, no Claude call. The focus does not flip
on one blip: another area takes over only when it leads by at least 1 in two sessions in a row,
or when it still leads after HOLD_DAYS. With fewer than MIN_SESSIONS finished talks there is not
enough to judge and the plan keeps its old order. Overrides (an unfinished activity, a long gap,
what the learner pinned by talking) are applied by the plan, above these scores. The reason is a
plain sentence built here, never by Claude, and holds no learner text."""

from dataclasses import dataclass
from datetime import datetime, timedelta

AREAS: tuple[str, ...] = ("grammar", "words", "situations")
MIN_SESSIONS = 3
HOLD_DAYS = 7
MIN_WORDS_GIVEN = 3  # words given in 7 days before the words area gets a vote
SITUATION_DAYS = 14


@dataclass(frozen=True)
class Signals:
    sessions: int  # finished talks
    recent_patterns: int  # active mistake patterns seen in the last 3 talks
    words_given: int  # last 7 days
    words_said: int
    situations_done: int  # situation talks finished in the last SITUATION_DAYS days


@dataclass(frozen=True)
class State:
    area: str | None = None
    challenger: str | None = None
    challenger_count: int = 0
    since: datetime | None = None  # when `area` took the lead


@dataclass(frozen=True)
class Decision:
    state: State
    scores: dict[str, int | None]
    reason: str | None  # set only when the lead just changed from an earlier area


def scores(s: Signals) -> dict[str, int | None]:
    """Need per area, 0 to 3; None when there is no signal (that area gets no vote)."""
    grammar: int | None = min(3, s.recent_patterns)
    words: int | None = None
    if s.words_given >= MIN_WORDS_GIVEN:
        rate = s.words_said / s.words_given
        words = 3 if rate < 0.34 else 2 if rate < 0.67 else 1 if rate < 1 else 0
    situations = 2 if s.situations_done == 0 else 1 if s.situations_done == 1 else 0
    return {"grammar": grammar, "words": words, "situations": situations}


def _reason(area: str, sc: dict[str, int | None]) -> str:
    if area == "words":
        return "I'm putting new words first this week."
    if area == "situations":
        return "I'm putting real-life conversations first this week."
    words = sc.get("words")
    if words is not None and words <= 1:
        return "I moved grammar to the front, because your words are going well."
    return "I moved grammar to the front, because some mistakes keep coming back."


def decide(s: Signals, state: State, now: datetime) -> Decision | None:
    """The area to lead with and the new state, or None when there is too little to judge."""
    if s.sessions < MIN_SESSIONS:
        return None
    sc = scores(s)
    voted = {a: v for a, v in sc.items() if v is not None}
    best = max(voted.values())
    if best == 0:  # everything is going well: keep what leads now
        return Decision(state, sc, None)
    order = ([state.area] if state.area else []) + list(AREAS)  # a tie keeps the current lead
    top = next((a for a in order if voted.get(a) == best), None)
    if top is None:
        return Decision(state, sc, None)
    if state.area is None:
        return Decision(State(top, None, 0, now), sc, None)
    current = voted.get(state.area, 0)
    if top == state.area or best < current + 1:
        return Decision(State(state.area, None, 0, state.since), sc, None)
    count = state.challenger_count + 1 if state.challenger == top else 1
    held = state.since is not None and now - state.since >= timedelta(days=HOLD_DAYS)
    if count >= 2 or held:
        return Decision(State(top, None, 0, now), sc, _reason(top, sc))
    return Decision(State(state.area, top, count, state.since), sc, None)
