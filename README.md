# Lilibo

A self-hosted, speaking-first English coach. You talk; the tutor listens to your
raw audio, replies by voice, gives one or two light corrections per turn, and
remembers your goals and recurring mistakes across sessions.

Lilibo is the app's name; the repository is still called `english-tutor`.

> Status: early MVP work. Expect things to change quickly.

## How it fits together

```
 Android app (Kotlin)                Self-hosted server (Python, FastAPI)
 ─────────────────────               ─────────────────────────────────────
 hold to talk ──── WAV ────────────▶ speech-to-text (faster-whisper)
                                     │
                                     ▼
                                     tutor brain (Claude API)
                                     + learner memory (SQLite)
                                     │
 play reply  ◀── text + audio ────── text-to-speech (Kokoro-FastAPI)
 show corrections
```

See [docs/architecture.md](docs/architecture.md) for details and the roadmap.

## Repository layout

| Path | What lives there |
|---|---|
| `server/` | FastAPI backend, run with Docker Compose on your own server |
| `android/` | Native Android client in Kotlin |
| `docs/` | Architecture notes; decision records in `docs/adr/` |

## Principles

- **Free software first.** Everything is self-hostable and FOSS, except the LLM API.
- **Your data stays yours.** Audio and learner memory live on your own server.
- **No secrets in the repo.** Configuration goes in `.env` files (see
  `server/.env.example`) and GitHub Actions secrets.

## Contributing

Issues and ideas go in GitHub Issues. See [CONTRIBUTING.md](CONTRIBUTING.md)
for workflow and coding conventions, and [CLAUDE.md](CLAUDE.md) for a short version.

## Licence

Lilibo is free software, released under the
[GNU Affero General Public License v3.0 or later](LICENSE).
If you run a modified version of the server for other people, the AGPL asks you
to offer them its source code (section 13).
