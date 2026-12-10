"""Data shapes shared by the API, the tutor and the store."""

from typing import Literal

from pydantic import BaseModel, Field

# A fixed list keeps the error log's counts meaningful across sessions.
ErrorPatternName = Literal[
    "articles",
    "past_tense",
    "other_tenses",
    "subject_verb_agreement",
    "question_word_order",
    "word_order",
    "word_choice",
    "prepositions",
    "plurals_and_countability",
    "pronouns",
    "missing_words",
    "pronunciation",
    "other",
]


class Correction(BaseModel):
    """One light correction of something the learner said."""

    original: str = Field(description="The learner's words, quoted exactly")
    corrected: str = Field(description="The natural, correct version")
    explanation: str = Field(description="One short sentence on why")
    pattern: ErrorPatternName = Field(description="The error category")


class TutorTurn(BaseModel):
    """What the tutor returns for one learner turn."""

    reply: str = Field(description="What the tutor says next, spoken aloud")
    corrections: list[Correction] = Field(
        default_factory=list, description="At most two corrections, most useful first"
    )


class ErrorPattern(BaseModel):
    pattern: ErrorPatternName
    example: str = Field(description="A real example from this session")
    fix: str


class SessionSummary(BaseModel):
    summary: str = Field(description="Two or three sentences on how the session went")
    strengths: list[str]
    errors: list[ErrorPattern] = Field(description="Recurring error patterns this session")
    focus_next: list[str] = Field(description="One or two focus areas for next time")


class Message(BaseModel):
    role: str  # "learner" or "tutor"
    text: str


class SessionOut(BaseModel):
    session_id: str
    greeting: str
    audio_format: str | None = None
    audio_base64: str | None = None


class TurnOut(BaseModel):
    turn_id: int
    transcript: str
    reply: str
    corrections: list[Correction]
    audio_format: str | None = None
    audio_base64: str | None = None


class SessionEndOut(SessionSummary):
    session_id: str
    learner_words: int
    tutor_words: int
    learner_word_share: float = Field(
        description="Share of all words spoken by the learner, 0 to 1 (higher is better)"
    )
