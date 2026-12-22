# CLAUDE.md

Guidance for AI assistants (and humans) working in this repository.
Read `CONTRIBUTING.md` for the full conventions; this file is the short version.

## Project

Lilibo (repo: english-tutor): a self-hosted, speaking-first English coach.
- `server/`: Python 3.12, FastAPI, SQLAlchemy + Alembic, SQLite (PostgreSQL later).
- `android/`: Kotlin, Jetpack Compose, MVVM, Hilt, Coroutines + Flow.
- `docs/adr/`: architecture decision records. Read them before changing architecture.
- `.claude/agents/` and `.claude/team/`: the AI team profiles, skill map and change process (ADR 0006). A thread starts by reading its own agent file.

## Rules

- Small pull requests, one concern each. Every PR is reviewed by the maintainer.
- Never commit secrets. Config comes from `.env` (server) or GitHub secrets (CI).
- Every change ships with tests. CI must be green before review.
- Significant design choices get a new ADR in `docs/adr/` (copy `0000-template.md`).
- Keep the Claude model configurable through `CLAUDE_MODEL`; never hard-code keys.
- Prefer boring, well-known libraries over clever code. No hacks "for now"
  without an issue that tracks removing them.

## Commands

Server (from `server/`):
- `pip install -e ".[dev]"` then `ruff check .`, `ruff format --check .`, `mypy app`, `pytest`
- `alembic upgrade head` applies database migrations
- `docker compose up --build` runs the full stack

Android (from `android/`):
- `./gradlew ktlintCheck detekt testDebugUnitTest assembleDebug`
