# Contributing

## Workflow

1. Every change starts from a GitHub Issue (bug, feature idea or task).
2. Branch from `main`; name it `feat/...`, `fix/...`, `docs/...` or `chore/...`.
3. Keep pull requests small and focused on one thing. Fill in the PR template.
4. CI must pass (lint, type checks, tests, build) before review.
5. Every pull request is reviewed by the maintainer before it is merged.
   Squash-merge, with a commit message in the imperative mood
   ("Add session summary endpoint").

## Architecture decisions

Significant choices (frameworks, protocols, data model, licences) are written
down as Architecture Decision Records in `docs/adr/`. Copy
`docs/adr/0000-template.md`, number it, and include it in the same PR as the
change. Never edit an accepted ADR; supersede it with a new one.

## Server conventions (`server/`)

- **Language:** Python 3.12, fully type-hinted. `mypy --strict` on `app/`.
- **Style:** `ruff check` and `ruff format` (line length 100).
- **Framework:** FastAPI with Pydantic models for every request and response.
  Business logic lives in plain modules, not in route functions.
- **Database:** SQLAlchemy 2.0 models; every schema change is an Alembic
  migration. SQLite for now, PostgreSQL-ready.
- **External services** (speech-to-text, Claude, text-to-speech) sit behind
  small interfaces, so tests use fakes and never call paid APIs.
- **Tests:** `pytest`; every endpoint has tests for success and failure paths.
- **Config:** `pydantic-settings`, read from environment or `.env`.
  `server/.env.example` lists every variable with a safe placeholder.
- **Logging:** standard `logging`; never log API keys, tokens or full audio.
- **Deployment:** Docker Compose on the VPS, behind HTTPS (reverse proxy).

## Android conventions (`android/`)

- **Language:** Kotlin, Jetpack Compose, Material 3. `minSdk` 26.
- **Architecture:** MVVM with unidirectional data flow: Compose UI →
  ViewModel (`StateFlow` of UI state) → repository → data sources.
- **Dependency injection:** Hilt.
- **Async:** Coroutines and Flow; no callbacks or RxJava.
- **Networking:** Retrofit + OkHttp + kotlinx.serialization.
- **Audio:** `AudioRecord` for raw 16 kHz mono PCM, saved as WAV.
- **Secrets:** the server URL and token are entered in app settings and kept
  in encrypted storage, never compiled into the APK.
- **Style and checks:** ktlint and detekt; unit tests for ViewModels and
  repositories with JUnit and kotlinx-coroutines-test.
- **Builds:** Gradle version catalog (`gradle/libs.versions.toml`).

## Secrets

Never commit API keys, tokens, keystores or `.env` files. Use:

- `server/.env` (copied from `server/.env.example`) for local and VPS config.
- GitHub Actions secrets for CI and release signing.

CI runs a gitleaks secret scan on every pull request.

## Releases

- **Android:** pushing a `v*` tag builds a signed APK in GitHub Actions and
  attaches it to a GitHub Release.
- **Server:** pull `main` on the server, then `docker compose up -d --build`;
  migrations run on start-up.
