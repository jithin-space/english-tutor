"""In-session coaching: rate each learner turn and tell the tutor how to steer.

The tutor should get the learner talking: go deeper after clear answers, and
simplify or change topic after short or unclear ones. Signals come from the
raw transcript (faster-whisper keeps fillers and repeated words).
"""

import re
from dataclasses import dataclass
from typing import Literal

Clarity = Literal["clear", "short", "unclear"]

SHORT_ANSWER_WORDS = 6
UNCLEAR_FILLER_RATIO = 0.15
UNCLEAR_RESTARTS = 2

_SINGLE_FILLERS = {"um", "umm", "uh", "uhh", "er", "erm", "ah", "hmm", "mm"}
# Phrases count only at the start of a clause ("..., you know, ..."), because
# inside a clause they are usually real content ("what kind of car").
_PHRASE_FILLERS = ("you know", "i mean")
_CLAUSE_START = r"(?:^|[,.;!?]\s*)"
# Doubled words that are correct English, not restarts.
_VALID_DOUBLES = {"that", "had", "is", "very", "so", "really", "no", "bye"}
_WORD = re.compile(r"[a-z']+")


@dataclass(frozen=True)
class TurnSignals:
    word_count: int
    filler_count: int
    restart_count: int
    clarity: Clarity


def rate_turn(transcript: str) -> TurnSignals:
    """Rates one learner turn from its transcript."""
    text = transcript.lower()
    words = _WORD.findall(text)
    fillers = sum(1 for w in words if w in _SINGLE_FILLERS)
    fillers += sum(len(re.findall(rf"{_CLAUSE_START}{p}\b", text.strip())) for p in _PHRASE_FILLERS)
    # A restart is a word said twice in a row ("I I went") or a cut-off
    # word marked by a dash ("we wen- we went").
    restarts = sum(
        1 for a, b in zip(words, words[1:], strict=False) if a == b and a not in _VALID_DOUBLES
    )
    restarts += len(re.findall(r"\w-(\s|$)", text))

    content_words = len(words) - fillers
    if content_words < SHORT_ANSWER_WORDS:
        clarity: Clarity = "short"
    elif fillers / max(len(words), 1) > UNCLEAR_FILLER_RATIO or restarts >= UNCLEAR_RESTARTS:
        clarity = "unclear"
    else:
        clarity = "clear"
    return TurnSignals(len(words), fillers, restarts, clarity)


# With this many minutes left the tutor starts to wind down; at zero it says goodbye.
WIND_DOWN_MINUTES = 2.0


def coaching_note(
    recent: list[TurnSignals], focus_patterns: list[str], minutes_left: float | None = None
) -> str:
    """Steering instructions for the tutor's next reply.

    `recent` holds the learner's turns in this session, oldest first; the last
    one is the turn being answered.
    """
    latest = recent[-1]
    lines = [
        f"Coaching note for this reply (the learner does not see this). Their last answer "
        f"was {latest.clarity}: {latest.word_count} words, {latest.filler_count} fillers, "
        f"{latest.restart_count} restarts."
    ]
    struggling = len(recent) >= 2 and all(s.clarity != "clear" for s in recent[-2:])
    if struggling:
        lines.append(
            "They have struggled for two answers in a row. Make it easier: rephrase your "
            "question more simply, give a choice between two options, or offer an easier, "
            "everyday topic."
        )
    elif latest.clarity == "clear":
        lines.append(
            "They answered clearly. Go deeper: ask for an example, a reason, a feeling or "
            "what happened next."
        )
    else:
        lines.append(
            "Their answer was short or hesitant. Encourage them warmly and ask an open "
            "question that is easy to answer with a small story."
        )
    if focus_patterns:
        lines.append(
            "Steer the conversation so they naturally practise: "
            + ", ".join(p.replace("_", " ") for p in focus_patterns)
            + ". For example, ask about past events to practise past tense. Do not "
            "announce a drill."
        )
    if minutes_left is not None and minutes_left <= 0:
        # This replaces the usual closing question: the session ends with this reply.
        lines.append(
            "The time the learner chose is over. This reply is the goodbye: one or two short, "
            "warm sentences that name one good thing about today, with no question and no new "
            "topic. If they just asked you something, answer it in one short sentence first. "
            "Set end_session to true."
        )
        return "\n".join(lines)
    if minutes_left is not None and minutes_left <= WIND_DOWN_MINUTES:
        lines.append(
            "The learner's chosen time is nearly up (about "
            f"{max(1, round(minutes_left))} minute left). Do not start a new topic: finish "
            "the thought you are on and begin to close, so that the goodbye can come in your "
            "next reply. You may say that time is almost up."
        )
    lines.append("End your reply with one open follow-up question about what they said.")
    return "\n".join(lines)
