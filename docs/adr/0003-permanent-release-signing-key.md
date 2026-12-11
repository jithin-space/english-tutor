# 0003. Sign every release with one permanent key

- Status: accepted (supersedes the release-signing part of 0002)
- Date: 2026-12-10

## Context

ADR 0002 let the release workflow fall back to a debug key when the signing
secrets were missing. Each CI runner creates a new debug key, so every such
release had a different signature, and Android refuses to install an update
signed with a different key. Jithin would have had to uninstall the app, and
lose its settings, for every update (issue #21).

## Decision

- Releases are signed with one permanent RSA 4096 key in a PKCS12 keystore that
  Jithin creates and backs up on his own machine (`docs/release.md`).
- CI gets it only through four secrets in a GitHub environment named `release`
  whose deployment rule allows only `v*` tags, so workflows on other branches
  (including agent branches) cannot read them.
- The release workflow fails if a secret is missing or the tagged commit is not
  on `main`, refuses a debug-signed result, prints the certificate's SHA-256
  fingerprint and deletes the decoded keystore at the end.
- `versionName` comes from the tag, and `versionCode` is derived from it
  (`major × 1,000,000 + minor × 1,000 + patch`) so it always increases.

## Consequences

- Updates install over the previous version and keep the app's settings.
- Losing the key means every user must uninstall and reinstall, so the backup
  matters. Google Play App Signing could take over key custody if the app is
  ever published there.
- Release tags must be plain `vMAJOR.MINOR.PATCH`; pre-release tags are refused.
