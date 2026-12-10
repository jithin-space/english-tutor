# 0002. Android client: token storage, audio capture and release signing

- Status: accepted
- Date: 2026-12-10

## Context

The Android client (issue #5) needs to keep the server's API token on the phone,
record a clean microphone signal for the server, and ship as an APK built by
GitHub Actions. `androidx.security:security-crypto` (EncryptedSharedPreferences),
the usual answer for the first point, is deprecated.

## Decision

- **Token storage:** the token is encrypted with AES-256-GCM using a key that is
  generated in, and never leaves, the Android Keystore. Only the ciphertext is
  written to Jetpack DataStore. The server URL is stored in plain DataStore.
  App backup is off, because a restored ciphertext cannot be decrypted on a new
  device anyway; the learner re-enters the token instead.
- **Audio:** `AudioRecord` with the `VOICE_RECOGNITION` source, 16 kHz mono 16-bit
  PCM, written straight to a WAV file. This source skips most device effects
  (noise suppression, gain control), which keeps the raw signal useful for later
  pronunciation analysis on the server.
- **Network:** HTTPS only. The app refuses plain `http://` URLs because the token
  travels with every request.
- **Release signing:** the release workflow signs with a keystore from GitHub
  secrets. Until Jithin adds one, it signs with a throwaway debug key so the
  pipeline still produces an installable APK. R8 minification is off for now.

## Consequences

- No deprecated security library, and no extra crypto dependency.
- Debug-signed releases cannot be installed over each other (each CI run has a new
  debug key), so the first real release needs the signing secrets.
- Testing against a server without HTTPS needs a tunnel or reverse proxy.
- Revisit minification once there are instrumented tests that would catch R8
  problems.
