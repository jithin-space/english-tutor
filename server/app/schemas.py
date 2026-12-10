"""Data shapes shared by the API, the tutor and the store."""

from pydantic import BaseModel, Field


class Correction(BaseModel):
    """One light correction of something the learner said."""

    original: str = Field(description="The learner's words, quoted exactly")
    corrected: str = Field(description="The natural, correct version")
    explanation: str = Field(description="One short sentence on why")
    pattern: str = Field(
        description=(
            "Error category in snake_case, e.g. articles, past_tense, "
            "question_word_order, word_choice, plurals, prepositions, pronunciation"
        )
    )


class TutorTurn(BaseModel):
    """What the tutor returns for one learner turn."""

    reply: str = Field(description="What the tutor says next, spoken aloud")
    corrections: list[Correction] = Field(
        default_factory=list, description="At most two corrections, most useful first"
    )


class ErrorPattern(BaseModel):
    pattern: str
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
