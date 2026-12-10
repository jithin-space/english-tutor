# Contributing

## Workflow

1. Open or pick a GitHub Issue for the change.
2. Work on a branch, keep pull requests small and focused on one thing.
3. Every pull request is reviewed before it is merged into `main`.

## Secrets

Never commit API keys, tokens, keystores or `.env` files. Use:

- `server/.env` (copied from `server/.env.example`) for local and VPS config.
- GitHub Actions secrets for CI and release signing.

CI runs a secret scan on every pull request.

## Releases

- **Android:** pushing a `v*` tag builds the APK in GitHub Actions and attaches
  it to a GitHub Release.
- **Server:** pull `main` on the server and run `docker compose up -d --build`.
