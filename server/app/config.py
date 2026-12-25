"""Server configuration, read from environment variables or a .env file."""

from functools import lru_cache
from pathlib import Path
from typing import Literal
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from pydantic import Field, field_validator, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

from .schemas import validate_tutor_name


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    # Shared secret the Android app sends as "Authorization: Bearer <token>".
    api_token: str = Field(min_length=32)

    # Claude. ANTHROPIC_API_KEY is read by the SDK itself.
    claude_model: str = "claude-opus-5-5"
    # Effort for conversational turns (low keeps replies fast) and summaries.
    claude_turn_effort: Literal["low", "medium", "high", "xhigh", "max"] = "low"
    claude_summary_effort: Literal["low", "medium", "high", "xhigh", "max"] = "medium"
    # Retry on a fallback model if the main model declines a request.
    claude_fallbacks: bool = True

    # Speech-to-text (faster-whisper).
    whisper_model: str = "small.en"
    whisper_device: str = "cpu"
    whisper_compute_type: str = "int8"
    # 5 is the most accurate; 1 (greedy) is the fastest and cuts speech-to-text time a lot on a
    # CPU, at a small cost in accuracy. Change it only after measuring (issue 28).
    whisper_beam_size: int = Field(default=5, ge=1, le=10)
    # Load the model and run it once at start-up, so the first turn is not the slow one.
    whisper_warmup: bool = True
    # Plays a short "Mm-hm" at once while the tutor thinks, in early turns (off until tried by ear).
    early_ack: bool = False

    # Text-to-speech (Kokoro-FastAPI, OpenAI-compatible endpoint).
    tts_url: str = "http://kokoro:8880"
    tts_voice: str = "af_heart"
    tts_speed: float = 0.95

    # Where the SQLite database and raw turn audio are stored.
    data_dir: Path = Path("data")

    # Interactive API docs at /docs. Off by default on a public server.
    enable_api_docs: bool = False
    # Proxies whose X-Forwarded-For is believed (only for counting wrong invite codes): the
    # local Caddy or Tailscale. A connection from anywhere else is counted by its own address.
    trusted_proxies: str = "127.0.0.0/8,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16"

    # Daily practice streak: a day counts when a session that day has at least this
    # many learner turns. Days are calendar days in the learner's time zone.
    practice_min_turns: int = Field(default=3, ge=1)
    # When the admin People page marks someone (issue #234).
    attention_quiet_days: int = Field(default=5, ge=1)
    attention_failed_percent: float = Field(default=10.0, ge=0, le=100)
    attention_limit_percent: int = Field(default=80, ge=1, le=100)
    learner_timezone: str = "Asia/Kolkata"
    # Claude prices in USD per million tokens, for CLAUDE_MODEL (see anthropic.com/pricing).
    # All four must be set for cost estimates; without them the cost report shows tokens only.
    claude_price_input: float | None = Field(default=None, ge=0)
    claude_price_cache_read: float | None = Field(default=None, ge=0)
    claude_price_cache_write: float | None = Field(default=None, ge=0)
    claude_price_output: float | None = Field(default=None, ge=0)

    # Per-turn performance rows (timings, tokens, errors; no learner text) older than this
    # many days are deleted when the server starts. 30 is the longest view.
    metrics_retention_days: int = Field(default=180, ge=30)
    # The read-only /admin dashboard (docs/admin.md). Off by default: a public server must not
    # expose it by accident. The cookie is Secure unless the host is localhost; set
    # ADMIN_COOKIE_SECURE=false only for plain http on a LAN.
    admin_enabled: bool = False
    # The sign-in of the admin page. When set, it (not API_TOKEN) opens /admin, and the page may
    # change things (add a person, ...). When unset the page stays view-only and API_TOKEN
    # opens it, as before. ADR 0008.
    admin_token: str | None = None
    admin_cookie_secure: bool | None = None
    # Answer /admin only to requests that carry Tailscale's `Tailscale-User-Login` header, which
    # `tailscale serve` adds for a signed-in tailnet device and never for Funnel. Set it to true
    # on a server whose learner routes are public (Funnel): the admin page then stays inside the
    # tailnet. Leave it false for a laptop or a server that is not public.
    admin_require_tailscale: bool = False
    # How long a new invite code works, and the address printed in its QR code (the CLI can
    # also be given --server).
    invite_days: int = Field(default=7, ge=1, le=60)
    public_url: str | None = None
    # Optional: another situations file (JSON) to use in place of the built-in pack of cards.
    situations_file: Path | None = None
    # Privacy (ADR 0007). REQUIRE_CONSENT (on by default) makes every route that records or
    # processes a person's voice or text answer 403 consent_required until they have accepted the
    # notice (POST /me/consent). The owner is recorded as consented (version 0) and is not asked.
    # CONSENT_VERSION is the current notice: raise it when the text changes and everyone with an
    # older version is asked again. A recording is deleted right after it is transcribed unless
    # KEEP_AUDIO_DAYS is above 0. USER_DAILY_TURN_LIMIT is per person per day in LEARNER_TIMEZONE
    # (0 = no limit); the admin can set another limit for one person.
    # Most sessions a person may start in a day (each makes a Claude call for the greeting).
    # Ending a session is always allowed, so the summary is never lost. 0 = no limit.
    user_daily_session_limit: int = Field(default=50, ge=0)
    # Three words for today (issue 198): off to switch the feature off without a deploy of code.
    words_enabled: bool = True
    require_consent: bool = True
    consent_version: int = Field(default=3, ge=1)
    keep_audio_days: int = Field(default=0, ge=0, le=365)
    # Keep a recording until its session ends, then delete it (what the v0.2 pronunciation
    # check needs). Sessions that are never ended lose their recordings after 24 hours.
    # KEEP_AUDIO_DAYS above 0 takes precedence.
    keep_audio_until_end: bool = False
    user_daily_turn_limit: int = Field(default=200, ge=0)
    # Nightly encrypted backups (docs/deploy.md). Off until BACKUP_KEY is set; make one with
    # `python -m app.backup keygen`. Keep a copy of the key away from the server.
    backup_key: str | None = None
    backup_dir: Path | None = None
    backup_keep_days: int = Field(default=14, ge=1, le=365)
    backup_hour_utc: int = Field(default=21, ge=0, le=23)
    # The tutor's name when the app does not send one. The learner can change it in the app.
    tutor_name: str = "Lily"
    # The session lengths the app may offer, in minutes (comma separated). Change this list to
    # change the choices: no code needs to change.
    session_minutes: str = "5,10,15"
    # A running topic or role-play nobody touched for this long (no /end) counts as unfinished,
    # so Lily can offer to resume it.
    activity_cutoff_minutes: int = Field(default=30, ge=5, le=720)

    @property
    def session_length_options(self) -> list[int]:
        return [int(part) for part in self.session_minutes.split(",") if part.strip()]

    @field_validator("session_minutes")
    @classmethod
    def _valid_minutes(cls, value: str) -> str:
        parts = [part.strip() for part in value.split(",") if part.strip()]
        if not parts or not all(p.isdigit() and 1 <= int(p) <= 120 for p in parts):
            raise ValueError("SESSION_MINUTES is a comma separated list of 1 to 120, e.g. 5,10,15")
        return value

    @field_validator("api_token")
    @classmethod
    def _reject_placeholder_token(cls, value: str) -> str:
        # It is also the admin sign-in, and the server may be reachable from the internet.
        if "change-me" in value.lower() or len(set(value)) < 12:
            raise ValueError("API_TOKEN looks like a placeholder; generate one with openssl")
        return value

    @field_validator("admin_token", mode="before")
    @classmethod
    def _valid_admin_token(cls, value: str | None) -> str | None:
        if value is None or not str(value).strip():
            return None  # a blank line in .env or compose means "no admin token"
        if len(value) < 32:
            raise ValueError("ADMIN_TOKEN must be at least 32 characters; use openssl rand")
        if "change-me" in value.lower() or len(set(value)) < 12:
            raise ValueError("ADMIN_TOKEN looks like a placeholder; generate one with openssl")
        return value

    @model_validator(mode="after")
    def _admin_token_differs(self) -> "Settings":
        if self.admin_token and self.admin_token == self.api_token:
            raise ValueError("ADMIN_TOKEN must differ from API_TOKEN")
        return self

    @field_validator("backup_key")
    @classmethod
    def _valid_backup_key(cls, value: str | None) -> str | None:
        if not value:
            return None
        from cryptography.fernet import Fernet

        try:
            Fernet(value.encode())
        except ValueError as exc:
            raise ValueError("BACKUP_KEY is not a valid key; make one with keygen") from exc
        return value

    @field_validator("tutor_name")
    @classmethod
    def _valid_tutor_name(cls, value: str) -> str:
        return validate_tutor_name(value)

    @field_validator("learner_timezone")
    @classmethod
    def _known_timezone(cls, value: str) -> str:
        try:
            ZoneInfo(value)
        except (ZoneInfoNotFoundError, ValueError) as exc:
            raise ValueError(
                f"LEARNER_TIMEZONE {value!r} is not a known IANA time zone, "
                "for example Asia/Kolkata or Europe/Berlin"
            ) from exc
        return value

    @property
    def timezone(self) -> ZoneInfo:
        return ZoneInfo(self.learner_timezone)


@lru_cache
def get_settings() -> Settings:
    return Settings()
