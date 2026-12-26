"""Data shapes shared by the API, the tutor and the store."""

import datetime as dt
import re
import unicodedata
from datetime import datetime
from typing import Literal

from pydantic import BaseModel, Field, field_validator, model_validator

from .names import validate_name_sound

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


class PlanChange(BaseModel):
    """A change to the plan that the learner asked for in words. The server checks it."""

    op: Literal["set_focus", "drop_step", "add_step"]
    value: str = Field(
        max_length=80, description="The skill or activity, in a few words, as the learner said it"
    )


class PracticeSet(BaseModel):
    """Short sentences for the practice of one repeated mistake (issue 202)."""

    sentences: list[str] = Field(
        description="Short sentences, each with exactly the named mistake in it, as the "
        "learner might say them, not copied from anything they said"
    )


class TutorTurn(BaseModel):
    """What the tutor returns for one learner turn."""

    reply: str = Field(description="What the tutor says next, spoken aloud, about 40 words at most")
    corrections: list[Correction] = Field(
        default_factory=list, description="At most two corrections, most useful first"
    )
    end_session: bool = Field(
        default=False,
        description="True only when your reply is a goodbye that closes the conversation, "
        "because the learner asked to stop or the time is up. Otherwise false.",
    )
    action: Literal[
        "none", "start_activity", "resume_activity", "show_progress", "show_plan", "change_plan"
    ] = Field(
        default="none",
        description="none unless the coaching note names an action to use, or the learner asks "
        "to see their progress (show_progress) or plan (show_plan)",
    )
    plan_change: PlanChange | None = Field(
        default=None,
        description="Only with action change_plan: when the learner asks to change their plan "
        "(set_focus: 'this week I want interview practice'; drop_step: 'stop the past-tense "
        "work'; add_step: 'add a client call'). Otherwise null.",
    )
    offer_declined: bool = Field(
        default=False,
        description="True only when the learner clearly said no to the pending offer",
    )
    practice_result: Literal["none", "correct", "still_wrong", "unclear", "stop"] = Field(
        default="none",
        description="Only while the coaching note says a practice of a repeated mistake is "
        "running: your judgement of the learner's last answer to the practice sentence "
        "(correct, still_wrong, unclear or stop). Otherwise none.",
    )


class ErrorPattern(BaseModel):
    pattern: ErrorPatternName
    example: str = Field(description="A real example from this session")
    fix: str


SUMMARY_SENTENCES = 3


class SessionSummary(BaseModel):
    summary: str = Field(
        description="How the session went, spoken to the learner in the tutor's voice ('you', "
        "'my questions', never 'the tutor'): exactly three short sentences. The first is a "
        "headline of about 10 words; the other two are about 12 words each"
    )
    strengths: list[str]
    errors: list[ErrorPattern] = Field(description="Recurring error patterns this session")
    focus_next: list[str] = Field(description="One or two focus areas for next time")
    focus_titles: list[str] = Field(
        default_factory=list,
        description="A title of at most 3 words for each focus area, in the same order, "
        "for example 'Past tense in stories'",
    )
    focus_why: list[str] = Field(
        default_factory=list,
        description="One short sentence (at most 100 characters) on why each focus area "
        "matters to this learner, in the same order",
    )
    focus_example: list[str] = Field(
        default_factory=list,
        description="One short example (at most 80 characters) of the better way to say it "
        "for each focus area, in the same order; empty text when there is none",
    )

    @model_validator(mode="after")
    def _short_summary(self) -> "SessionSummary":
        """The Summary shows a headline and two sentences in the first view: keep the first
        three whole sentences and drop the rest. A sentence is never cut in the middle."""
        sentences = re.split(r"(?<=[.!?])\s+", " ".join(self.summary.split()))
        self.summary = " ".join(sentences[:SUMMARY_SENTENCES])
        return self

    @model_validator(mode="after")
    def _titles_match_focus_areas(self) -> "SessionSummary":
        """One short title per focus area: cut long ones to 3 words and fill in missing ones
        (and those of sessions saved before titles existed) from the start of the focus text."""
        titles = [" ".join(t.split()[:3]) for t in self.focus_titles]
        for text in self.focus_next[len(titles) :]:
            titles.append(" ".join(text.split()[:3]))
        self.focus_titles = titles[: len(self.focus_next)]
        # Why and example are optional: a missing one is "" and the app leaves it out.
        for name, limit in (("focus_why", 100), ("focus_example", 80)):
            texts = [" ".join(t.split())[:limit] for t in getattr(self, name)]
            texts += [""] * (len(self.focus_next) - len(texts))
            setattr(self, name, texts[: len(self.focus_next)])
        return self


FactCategory = Literal[
    "work", "goals", "people", "upcoming_events", "interests", "hard_situations", "life"
]


class FactUpdate(BaseModel):
    """A change to the learner's profile, extracted from a session."""

    action: Literal["add", "update", "remove"]
    key: str = Field(
        description="Short snake_case id. Reuse an existing key to update or remove a fact."
    )
    category: FactCategory
    fact: str = Field(description="One short sentence in the third person")

    @field_validator("key")
    @classmethod
    def _normalise_key(cls, value: str) -> str:
        """Claude may return "Client-Call"; store it as "client_call"."""
        key = re.sub(r"[^a-z0-9]+", "_", value.lower()).strip("_")[:64]
        return key or "fact"


ToneKindName = Literal["soften_requests", "thank_and_close", "soften_disagreement"]


class ToneNote(BaseModel):
    """One sentence of the learner's that was too blunt for the setting, with a friendlier way."""

    kind: ToneKindName
    example: str = Field(max_length=100, description="The learner's own sentence, quoted")
    better: str = Field(max_length=100, description="A friendlier way to say the same")


class SessionReview(SessionSummary):
    """What Claude returns at the end of a session: the summary plus profile changes."""

    profile_updates: list[FactUpdate] = Field(
        description="Durable facts learned or changed this session; empty if none"
    )
    tone_notes: list[ToneNote] = Field(
        default_factory=list,
        description="At most two blunt sentences, only for a role-play that asked for polite "
        "wording; empty otherwise",
    )


class Greeting(BaseModel):
    text: str = Field(description="The tutor's spoken opening line")


class Message(BaseModel):
    role: str  # "learner" or "tutor"
    text: str


PERSON_NAME_MAX = 40


def validate_person_name(value: str) -> str:
    """A learner's name: letters of any script (with accents and marks), spaces, hyphens,
    apostrophes and full stops; 1 to 40 characters with at least one letter. Numbers, emoji and
    symbols cannot be spoken, so they are refused (issue 277)."""
    name = " ".join(value.strip().replace("\u2019", "'").split())
    allowed = all(unicodedata.category(c)[0] in "LM" or c in " '-." for c in name)
    if not 1 <= len(name) <= PERSON_NAME_MAX or not allowed or not any(c.isalpha() for c in name):
        raise ValueError(
            "Please use letters only. Numbers and symbols cannot be spoken. 1 to 40 characters."
        )
    return name


def validate_tutor_name(value: str) -> str:
    """A tutor name is 1 to 20 letters, with at most one space, apostrophes or hyphens inside.

    Letters include combining marks, so names in Hindi and other scripts work.

    The name goes into the prompt as plain data, so anything that could read as an
    instruction (punctuation, digits, newlines, long text) is refused.
    """
    name = value.strip().replace("\u2019", "'")  # phone keyboards type a curly apostrophe
    allowed = all(unicodedata.category(c)[0] in "LM" or c in " '-" for c in name)
    if (
        not 1 <= len(name) <= 20
        or not allowed
        or not name[0].isalpha()
        or "  " in name
        or name.count(" ") > 1
    ):
        raise ValueError("Tutor name must be 1 to 20 letters (spaces, ' and - allowed inside)")
    return name


class SessionIn(BaseModel):
    tutor_name: str | None = None
    topic: str | None = None
    topic_mode: Literal["free", "tutor_pick", "random"] = "tutor_pick"
    # "random": the server picks a topic from its list of everyday topics (never a card, never
    # one of the learner's last topics). "tutor_pick": no topic; Lily offers the plan's step.
    # How long the learner wants to practise, in minutes. It must be one of SESSION_MINUTES.
    minutes: int | None = Field(default=None, ge=1, le=120)
    # The suggestion the learner tapped, from GET /opening. Stale or unknown ids are not errors.
    suggestion_id: str | None = Field(default=None, max_length=20)
    # A situation card from GET /situations. It wins over a topic.
    situation_id: str | None = Field(default=None, max_length=40)
    # A past conversation from GET /conversations: the new session takes up its topic or card
    # and Lily recaps where it stopped. It wins over everything above.
    continue_session_id: str | None = Field(default=None, max_length=32)

    @field_validator("topic")
    @classmethod
    def _topic(cls, value: str | None) -> str | None:
        return _one_line(value, 100)

    @model_validator(mode="after")
    def _topic_matches_mode(self) -> "SessionIn":
        if self.topic_mode == "free" and not self.topic:
            raise ValueError("topic is required when topic_mode is free")
        if self.topic_mode in ("tutor_pick", "random"):
            self.topic = None
        return self

    @field_validator("tutor_name")
    @classmethod
    def _valid_name(cls, value: str | None) -> str | None:
        return None if value is None else validate_tutor_name(value)


class TopicIn(BaseModel):
    topic: str

    @field_validator("topic")
    @classmethod
    def _topic(cls, value: str) -> str:
        cleaned = _one_line(value, 100)
        if not cleaned:
            raise ValueError("topic must have 1 to 100 characters")
        return cleaned


class TopicOut(BaseModel):
    topic: str
    reply: str
    audio_format: str | None = None
    audio_base64: str | None = None


class SuggestionOut(BaseModel):
    id: str = Field(description="Opaque; send it back as suggestion_id")
    type: str = Field(
        description="topic, roleplay, mistake_practice, words or free_chat; "
        "show an unknown type generically with the title"
    )
    title: str
    why: str
    recap: str | None = Field(default=None, description="Lily's last line, for a resume only")


class IdeaOut(BaseModel):
    """One suggestion for Home. `id` goes back in POST /sessions as suggestion_id."""

    id: str
    title: str
    why: str = Field(description="About 40 characters")
    icon: str = Field(
        description="brief, people, spark, clock, bank, sun, book, plane, coffee, chat"
    )
    kind: Literal["resume", "step", "card", "goal"]
    situation_id: str | None = None


class OpeningOut(BaseModel):
    kind: Literal["resume", "step", "free"]
    suggestion: SuggestionOut | None = None
    suggestions: list[IdeaOut] = Field(
        default_factory=list, description="Up to 3 ideas for Home; the first is the main card"
    )
    note: str | None = Field(
        default=None, description="What Lily changed in the plan, in one sentence"
    )
    actions: list[str] = Field(description="The actions a turn reply may carry")


class SessionOut(BaseModel):
    suggestion_accepted: bool | None = Field(
        default=None, description="null when no suggestion_id was sent"
    )
    suggestion: SuggestionOut | None = Field(
        default=None, description="The offer Lily made in her greeting, if any"
    )
    session_id: str
    minutes: int | None = None  # the length the session was started with
    tutor_name: str  # the name this session uses: the app's, else the profile's, else TUTOR_NAME
    topic: str | None = None
    situation_id: str | None = None  # the card the session started from
    greeting: str
    audio_format: str | None = None
    audio_base64: str | None = None


class TurnOut(BaseModel):
    turn_id: int
    transcript: str
    reply: str
    corrections: list[Correction]
    end_session: bool = False  # the reply is a goodbye: play it, then end the session
    action: str = "none"  # see GET /opening; unknown values must be ignored
    topic: str | None = None  # the new topic, only when start/resume was just accepted
    words_said: list[str] = Field(
        default_factory=list, description="Today's words this answer ticked (see GET /words/today)"
    )
    audio_format: str | None = None
    audio_base64: str | None = None


class WordOut(BaseModel):
    word: str
    meaning: str
    example: str
    said: bool = Field(description="The learner said it today; Lily saying it does not count")


class WordsOut(BaseModel):
    """Today's three words (issue 198). Empty `words` means show nothing: a new learner, the
    feature is off, or it failed."""

    words: list[WordOut] = Field(default_factory=list)
    said: int = 0
    total: int = 0
    week_said: int = Field(default=0, description="Words said in the last 7 days")
    week_total: int = Field(default=0, description="Words given in the last 7 days")


class ExtendOut(BaseModel):
    minutes_left: float = Field(description="Time left now, counted from the chosen length plus 5")
    extension_minutes: int = Field(description="What was added (5); a second one is not offered")


class ToneTipOut(BaseModel):
    """One wording tip for the Summary card (issue 265). Words only, never a score."""

    kind: str = Field(description="Send it back to /tips/{kind}/dismiss or /tips/{kind}/practise")
    title: str = Field(description="For example 'Softer requests'")
    why: str
    instead_of: str = Field(description="The learner's own sentence")
    example: str = Field(description="A friendlier way to say it")
    note: str = Field(description="Always shown under the example")


class SpokenLine(BaseModel):
    """One sentence Lily says on the Summary, read aloud with POST /speak."""

    text: str
    tag: Literal[
        "summary.how_it_went", "summary.went_well", "summary.worth_fixing", "summary.next_step"
    ] = Field(description="The part of the page this line is about: scroll to it and light it")
    action: Literal["practise_next", "go_home"] | None = Field(
        default=None,
        description="The next useful button to light after this line; nothing starts without a tap",
    )


class SessionEndOut(SessionSummary):
    session_id: str
    learner_words: int
    tutor_words: int
    learner_word_share: float = Field(
        description="Share of all words spoken by the learner, 0 to 1 (higher is better)"
    )
    current_streak_days: int = Field(description="Practice days in a row, as in GET /stats")
    practised_today: bool
    spoken: list[SpokenLine] = Field(
        default_factory=list,
        description="What Lily says aloud, one or two lines in order; read each with POST /speak",
    )
    words: WordsOut | None = Field(
        default=None,
        description="Today's words after this talk, with `words_said` listing those it ticked",
    )
    words_said: list[str] = Field(
        default_factory=list, description="Today's words this talk ticked, for the Summary"
    )
    tone_tip: ToneTipOut | None = Field(
        default=None,
        description="A wording tip for the Summary card, or null: then the app shows nothing",
    )


class SummaryOut(BaseModel):
    """The summary of an ended talk (issue 291)."""

    status: Literal["pending", "ready", "failed"]
    result: SessionEndOut | None = Field(
        default=None, description="Set when ready: the same answer POST /end gives"
    )


class SpeakingRates(BaseModel):
    learner_words: int
    fillers_per_100_words: float | None = Field(description="Null when no words were spoken")
    restarts_per_100_words: float | None = Field(description="Null when no words were spoken")


class DayStats(SpeakingRates):
    date: dt.date
    sessions: int = Field(description="Practice sessions started that day")
    minutes: float = Field(
        default=0.0, description="Minutes spent in those sessions (start to the last answer)"
    )


class Metric(BaseModel):
    """One Progress measure. `value` is null while `need` says what is still missing."""

    value: float | None
    previous: float | None = Field(description="Last week, only when both weeks have enough words")
    delta: float | None = Field(description="value minus previous; null when not comparable")
    series: list[float | None] = Field(description="The last 7 days, oldest first; null = no data")
    need: str | None = Field(description="What is still missing for a value, e.g. '5 answers'")


class FillersDirection(BaseModel):
    """Only a direction, never a number."""

    direction: Literal["down", "steady", "up"] | None
    need: str | None


class StartingPoint(BaseModel):
    since: dt.date = Field(description="The first day of practice")
    talks: int = Field(description="Talks in the starting window (at most 3)")
    words: int = Field(description="Words the learner said in them")


class Unlock(BaseModel):
    id: Literal["trends", "fillers", "mistakes"]
    unlocked: bool
    need: str | None


class MistakeProgress(BaseModel):
    pattern: str
    label: str
    example: str = Field(description="The learner's own last sentence with this mistake")
    fix: str
    state: Literal["working", "came_back", "fixed"]
    talks: int = Field(description="In how many talks it showed up")


class FocusOut(BaseModel):
    """The one skill to keep working on (Home, issue 203): the learner's top active mistake."""

    pattern: str
    title: str = Field(description="A short name, for example 'Past tense in stories'")
    state: Literal["working", "came_back"] = Field(
        description="working: growing; came_back: a mistake marked fixed that returned (bud)"
    )
    why: str = Field(description="One line, for example 'It came back in 3 talks.'")
    example: str = Field(description="The learner's own last sentence with this mistake")
    fix: str = Field(description="The better way to say it, for the tiny example box")
    talks: int


class FocusOutWrapper(BaseModel):
    focus: FocusOut | None = Field(
        default=None, description="null for a new learner or when nothing is active: show nothing"
    )


class ProgressOut(BaseModel):
    starting_point: StartingPoint | None
    talking_share: Metric = Field(
        description="Percent of the words in talks that were the learner's"
    )
    words_per_answer: Metric
    different_words: Metric = Field(description="Different words said in the week")
    practice_minutes: Metric
    fillers: FillersDirection
    unlocks: list[Unlock]
    mistakes: list[MistakeProgress] = Field(description="Empty until 3 talks")


class StatsOut(BaseModel):
    current_streak_days: int = Field(
        description="Practice days in a row up to today, or up to yesterday if not yet today"
    )
    longest_streak_days: int
    practised_today: bool
    practice_days_last_7: int
    practice_days_last_30: int
    total_sessions: int = Field(description="Sessions that count as practice")
    total_learner_words: int
    minutes_last_7: float = Field(
        default=0.0, description="Practice minutes in the last 7 days, an hour at most a session"
    )
    last_7_days: list[DayStats] = Field(description="Oldest first, ending today")
    rates_last_7_days: SpeakingRates
    rates_previous_7_days: SpeakingRates = Field(description="The 7 days before those")
    progress: ProgressOut | None = Field(
        default=None, description="The Progress page; the server fills it in for GET /stats"
    )


class Spread(BaseModel):
    """Typical and slow-end time in milliseconds over `n` turns (nearest-rank p95)."""

    n: int
    median_ms: int | None
    p95_ms: int | None


class TokenAverages(BaseModel):
    input: float | None
    cache_read: float | None
    output: float | None


class DayPerformance(BaseModel):
    date: dt.date
    turns: int
    errors: int
    total: Spread


class PerformanceWindow(BaseModel):
    days: int
    turns: int
    errors: int
    error_rate: float | None  # failed attempts / attempts: a retry counts as its own attempt
    errors_by_name: dict[str, int]  # e.g. {"tutor_timeout": 2, "audio_unreadable": 1}
    total: Spread
    stages: dict[str, Spread]
    tokens: TokenAverages
    average_upload_bytes: float | None
    per_day: list[DayPerformance]


class SessionPerformance(BaseModel):
    session_id: str
    started_at: dt.datetime
    turns: int
    errors: int
    total: Spread
    upload: Spread
    app_version: str | None
    network: str | None


class UserPerformance(BaseModel):
    user_id: int
    turns: int
    errors: int
    total: Spread


class PerformanceOut(BaseModel):
    generated_at: dt.datetime
    windows: list[PerformanceWindow]
    sessions: list[SessionPerformance]
    users: list[UserPerformance] = []  # per person, slowest first


class CostBucket(BaseModel):
    calls: int
    input_tokens: int
    cache_read_tokens: int
    cache_write_tokens: int
    output_tokens: int
    usd: float | None  # null until all four prices are set in the settings


class CostSession(BaseModel):
    session_id: str
    started_at: dt.datetime
    total: CostBucket
    by_call: dict[str, CostBucket]


class CostOut(BaseModel):
    model: str  # the configured CLAUDE_MODEL the prices are meant for
    days: int
    prices_set: bool
    sessions_counted: int
    ended_sessions_counted: int  # sessions with a summary call: the ones the average uses
    models: list[str]  # every model that answered; prices only fit the configured one
    total: CostBucket
    average_usd_per_session: float | None
    by_call: dict[str, CostBucket]
    by_user: dict[str, CostBucket] = {}  # keyed by user id
    sessions: list[CostSession]


FeedbackKind = Literal["bug", "idea", "tutor", "other"]
FeedbackTopic = Literal["voice", "conversation", "design", "speed", "problem", "idea"]
FEEDBACK_TOPICS_MAX = 3
FEEDBACK_TEXT_MAX = 1000


# Bidi override and isolate controls can disguise text. Other format characters, such as the
# zero-width joiner, stay because emoji sequences and some scripts need them.
BIDI_CONTROLS = frozenset("\u202a\u202b\u202c\u202d\u202e\u2066\u2067\u2068\u2069")


def _clean_text(value: str | None) -> str | None:
    """Trims the text and drops control characters. It stays plain data: nothing reads it
    as an instruction."""
    if value is None:
        return None
    cleaned = "".join(
        ch
        for ch in value
        if ch in "\n\t" or (unicodedata.category(ch) != "Cc" and ch not in BIDI_CONTROLS)
    ).strip()
    return cleaned or None


class _FeedbackBase(BaseModel):
    text: str | None = Field(default=None, max_length=FEEDBACK_TEXT_MAX)
    kind: FeedbackKind = "other"
    topics: list[FeedbackTopic] = Field(
        default_factory=list,
        max_length=FEEDBACK_TOPICS_MAX,
        description="What it is about: voice, conversation, design, speed, problem, idea",
    )
    app_version: str | None = Field(default=None, max_length=32)
    device_model: str | None = Field(default=None, max_length=64)
    network: str | None = Field(default=None, max_length=16)

    @field_validator("text", "app_version", "device_model", "network")
    @classmethod
    def _clean(cls, value: str | None) -> str | None:
        return _clean_text(value)

    @field_validator("topics")
    @classmethod
    def _unique(cls, value: list[str]) -> list[str]:
        return list(dict.fromkeys(value))


class SessionFeedbackIn(_FeedbackBase):
    rating: int = Field(ge=1, le=5)


class AppFeedbackIn(_FeedbackBase):
    rating: int | None = Field(default=None, ge=1, le=5)

    @model_validator(mode="after")
    def _needs_something(self) -> "AppFeedbackIn":
        if not self.text and self.rating is None:
            raise ValueError("Feedback outside a session needs a rating or some text")
        return self


class FeedbackAck(BaseModel):
    id: int
    replaced: bool = False


class FeedbackSessionStats(BaseModel):
    """How the session went, from its metrics. Numbers only, no conversation text."""

    turns: int
    failed_turns: int
    average_turn_ms: int | None  # server time per successful turn
    usd: float | None  # None without CLAUDE_PRICE_* settings


class FeedbackOut(BaseModel):
    id: int
    created_at: dt.datetime
    session_id: str | None
    kind: FeedbackKind
    rating: int | None
    topics: list[FeedbackTopic] = Field(default_factory=list)
    text: str | None
    app_version: str | None
    device_model: str | None
    network: str | None
    read: bool
    session: FeedbackSessionStats | None = None


class FeedbackListOut(BaseModel):
    count: int
    feedback: list[FeedbackOut]


class MarkReadIn(BaseModel):
    ids: list[int] | None = None  # None: every unread item


class FirstSoundIn(BaseModel):
    """What only the app can measure: from the learner letting go of the talk control to the
    first sound of the tutor's reply. Up to ten minutes; a longer wait is not a measure."""

    first_sound_ms: int = Field(ge=0, le=600_000)
    network: str | None = Field(default=None, max_length=16)

    @field_validator("network")
    @classmethod
    def _clean_network(cls, value: str | None) -> str | None:
        return _clean_text(value)


class MarkReadOut(BaseModel):
    marked: int


class RedeemIn(BaseModel):
    code: str = Field(max_length=64)
    device_name: str = Field(default="phone", max_length=64)

    @field_validator("device_name")
    @classmethod
    def _clean_device(cls, value: str) -> str:
        return _clean_text(value) or "phone"


class RedeemOut(BaseModel):
    token: str
    user_id: int
    display_name: str
    tutor_name: str | None = None


def _one_line(value: str | None, limit: int) -> str | None:
    """Plain single-line text: control characters and line breaks become spaces, so a
    field cannot fake a heading or a new instruction line."""
    if value is None:
        return None
    cleaned = " ".join(
        "".join(
            " " if ch in "\n\t\r" else ch
            for ch in value
            if ch in "\n\t\r" or (unicodedata.category(ch) != "Cc" and ch not in BIDI_CONTROLS)
        ).split()
    )
    if len(cleaned) > limit:
        raise ValueError(f"At most {limit} characters")
    return cleaned or None


class ProfileIn(BaseModel):
    """PUT /me replaces the profile: a field left out is cleared (display_name is kept)."""

    display_name: str | None = None
    tutor_name: str | None = None
    level: Literal["beginner", "intermediate", "advanced"] | None = None
    strictness: Literal["gentle", "normal", "strict"] | None = None
    goals: str | None = None
    job_domain: str | None = None
    native_language: str | None = None
    interests: list[str] = Field(default_factory=list)
    daily_target_minutes: int | None = Field(default=None, ge=5, le=60)
    age_group: Literal["18_24", "25_34", "35_44", "45_plus", "prefer_not_to_say"] | None = None
    name_sound: str | None = None
    wording_tips: bool | None = Field(
        default=None, description="Wording tips on or off; left out keeps what is saved"
    )

    @field_validator("name_sound")
    @classmethod
    def _sound(cls, value: str | None) -> str | None:
        return validate_name_sound(value) if value and value.strip() else None

    @field_validator("display_name")
    @classmethod
    def _name(cls, value: str | None) -> str | None:
        return _one_line(value, 50)

    @field_validator("tutor_name")
    @classmethod
    def _tutor(cls, value: str | None) -> str | None:
        return None if not value else validate_tutor_name(value)

    @field_validator("goals", "job_domain")
    @classmethod
    def _text(cls, value: str | None) -> str | None:
        return _one_line(value, 200)

    @field_validator("native_language")
    @classmethod
    def _language(cls, value: str | None) -> str | None:
        return _one_line(value, 50)

    @field_validator("interests")
    @classmethod
    def _interests(cls, value: list[str]) -> list[str]:
        if len(value) > 10:
            raise ValueError("At most 10 interests")
        tags: list[str] = []
        for raw in value:
            tag = _one_line(raw, 30)
            if tag and tag.lower() not in {t.lower() for t in tags}:
                tags.append(tag)
        return tags


class ProfileOut(BaseModel):
    user_id: int
    display_name: str
    tutor_name: str | None  # what the learner chose; null when they have not chosen one
    session_minutes: list[int]  # the lengths a session can be started with (SESSION_MINUTES)
    default_tutor_name: str  # TUTOR_NAME: the name a session gets when tutor_name is null
    level: str | None
    strictness: str | None
    goals: str | None
    job_domain: str | None
    native_language: str | None
    interests: list[str]
    daily_target_minutes: int | None
    consent_version: int | None
    consent_at: str | None
    adult_confirmed_at: str | None
    age_group: str | None
    name_sound: str | None  # English letters for how to say the name; null when not given
    welcomed_at: str | None  # null until the welcome flow is done: a new phone skips it if set
    wording_tips: bool  # Settings > Practice > Wording tips; on by default


class ConsentGuideIn(BaseModel):
    text: str = Field(
        min_length=1, max_length=1500, description="The consent title and lines as the app shows"
    )
    closing: bool = Field(
        default=True,
        description="Add 'If you agree, tick both boxes, then tap Continue.'; false for a "
        "single opened line",
    )


class NameSpeakIn(BaseModel):
    """What to say: the spelling to try, or nothing to say the saved name as it is."""

    name_sound: str | None = None

    @field_validator("name_sound")
    @classmethod
    def _sound(cls, value: str | None) -> str | None:
        return validate_name_sound(value) if value and value.strip() else None


class SpeakIn(BaseModel):
    text: str = Field(min_length=1, max_length=700, description="One line of Lily's to read aloud")

    @field_validator("text")
    @classmethod
    def _clean(cls, value: str) -> str:
        cleaned = " ".join(value.split())
        if not cleaned:
            raise ValueError("Nothing to say")
        return cleaned


class SpeakWord(BaseModel):
    word: str
    start_ms: int
    end_ms: int


class SpeakOut(BaseModel):
    audio_format: str
    audio_base64: str
    words: list[SpeakWord] | None = Field(
        default=None, description="Word times in ms from the start; null: highlight the sentence"
    )


class NameSpeakOut(BaseModel):
    spoken: str = Field(description="The letters that were sent to the voice")
    audio_format: str | None
    audio_base64: str | None


class WelcomeIn(BaseModel):
    """Which welcome steps the person answered and which they skipped: only the step names,
    never what they said. The server logs counts."""

    answered: list[Literal["name", "goals", "work", "level", "age_group", "talk_guide"]] = Field(
        default_factory=list, max_length=6
    )
    skipped: list[Literal["name", "goals", "work", "level", "age_group", "talk_guide"]] = Field(
        default_factory=list, max_length=6
    )


class ConsentIn(BaseModel):
    version: int = Field(ge=1, description="The version number of the notice the app showed")
    adult_confirmed: bool

    @field_validator("adult_confirmed")
    @classmethod
    def _adult(cls, value: bool) -> bool:
        if not value:
            raise ValueError("The 18 or older confirmation is required")
        return value


class FactOut(BaseModel):
    key: str
    category: str
    fact: str
    updated_at: str


class PlanStepOut(BaseModel):
    id: str = Field(description="Opaque id; send it back as is")
    kind: str = Field(
        description="topic, roleplay, mistake_practice, words or free_chat; "
        "show an unknown kind generically"
    )
    title: str
    why: str = Field(description="One short line (120 characters at most) on why Lily suggests it")
    done_today: bool = Field(
        default=False, description="The learner finished a talk with this title today"
    )


class PlanOut(BaseModel):
    focus_skill: str | None = None
    steps: list[PlanStepOut] = Field(default_factory=list)
    change_note: str | None = Field(
        default=None, description="One light sentence on what Lily changed after the last session"
    )
    reason: str | None = Field(
        default=None,
        description="Why Lily put this skill area first, one plain sentence; shown as guidance",
    )
    done_today: int = Field(default=0, description="Talks finished today, for the Done today tick")
    updated_at: datetime | None = None


class ConversationOut(BaseModel):
    id: str
    title: str = Field(description="The topic or card title, or 'Free talk'")
    started_at: dt.datetime
    minutes: float = Field(description="Start to the learner's last answer, an hour at most")
    learner_share: int | None = Field(
        description="Percent of the spoken words that were the learner's; null if none"
    )
    stopped_halfway: bool = Field(
        description="Cut off: never ended and not touched for the cut-off time. A conversation "
        "the learner ended on purpose is false."
    )
    last_tutor_line: str | None = Field(description="The tutor's last sentence, at most 200 chars")
    situation_id: str | None = None


class ConversationListOut(BaseModel):
    conversations: list[ConversationOut]
    next_before: dt.datetime | None = Field(
        description="Send as ?before= to get the next page; null when there is no more"
    )


class ConversationMessageOut(BaseModel):
    role: str = Field(description="learner or tutor")
    text: str
    at: dt.datetime


class ConversationDetailOut(ConversationOut):
    messages: list[ConversationMessageOut]


class KeepOut(BaseModel):
    id: str
    icon: str = Field(description="mic, chat, bars, pencil, clock, plan, person, bulb, star, gear")
    title: str = Field(description="{tutor} stands for the tutor's own name")
    text: str
    sees: Literal["you", "operator"]


class WhoSeesOut(BaseModel):
    title: str
    text: str


class KeepsOut(BaseModel):
    version: int = Field(description="The notice version these words belong to")
    items: list[KeepOut]
    who_sees: list[WhoSeesOut]
    always: str


class SituationOut(BaseModel):
    id: str
    title: str
    line: str
    goal: str
    lily_plays: str
    icon: str


class SituationListOut(BaseModel):
    situations: list[SituationOut]
