# 0007. Accounts, invite codes and per-user data

- Status: accepted by Jithin on 2026-12-13 (planning meeting and PR 91 merge card)
- Date: 2026-12-13

## Context

Today the server serves one person. There is one shared `API_TOKEN` in `.env`, one
learner memory, one error log and one practice streak. Jithin wants a beta for 5 to 15
people (and later more), each with their own sessions, mistakes, stats, memory and
tutor settings, so that practice can be personalised from stored context (issue #69).

Forces:

- **Native app, no web login.** The phone must get its credential without a person
  pasting a 64-character token by hand.
- **Personal data.** Voices and conversations are personal data. India's DPDP Rules
  (notified 14 Nov 2025, 18-month phase-in) expect clear consent, erasure on request
  and reasonable security (see `research/Multi-user readiness - Jimmy (Dec 2026).md`).
  Keeping less is the cheapest compliance. This is not legal advice.
- **Small team, boring parts.** One server, SQLite today, PostgreSQL later (CLAUDE.md).
  No extra service that doubles RAM or adds failure modes.
- **Existing single-user setups must keep working** and keep their data, with no
  re-pairing of the phone.
- **Cost.** More users means more Claude spend. The operator needs to see it per user
  and be able to stop it (the cost report from PR 86 already stores calls).

## Decision

### 1. Built-in accounts, invite codes, one token per phone

- A `users` table. The operator (admin) creates a user and gets a **one-time invite
  code**, shown as text and as a QR code carrying the server address and the code:
  `englishtutor://connect?server=https://tutor.example.org&code=<code>`.
- The app scans the QR code (or the person types the code) and calls
  `POST /auth/redeem {code, device_name}`. The server answers with the person's own
  **token** and profile. The app stores the token as it stores the current one.
  Nobody ever types a token.
- Invite codes: 128 random bits, single use, expire after 7 days (setting), stored
  only as a SHA-256 hash. Tokens: 256 random bits, stored only as a SHA-256 hash in
  `user_tokens` (user, device name, created, last used, revoked). A fast hash is right
  here because the values are random, not chosen by a person. Lookup is by hash.
  `last_used` is written at most once a minute per token, so a request is not a write.
- **Redeeming is one atomic step**: `UPDATE invites SET used_at=... WHERE id=? AND
  used_at IS NULL`, and the row count must be 1, so two phones cannot use one code.
  `/auth/redeem` is unauthenticated, so it is rate limited per IP, and a wrong code
  waits a short, fixed delay before it answers. 128 random bits cannot be guessed, but
  the route can still be flooded.
- The `englishtutor://` link in the QR is data, not a promise that the app opens: another
  Android app can claim the scheme. The app reads the QR in its own camera screen.
- A person can have several phones (one token each). The admin can revoke one token or
  disable a user; a disabled user gets 401 on the next request. `POST /auth/logout`
  revokes the calling token.
- **Admin is a property of a user, not of a string.** `users.is_admin` (boolean) is set
  for the owner. `/metrics/*` and the admin CLI check that flag. `API_TOKEN` from `.env`
  stays as the owner's first token and as the bootstrap for the CLI, which runs inside
  the container (`python -m app.admin invite|list|disable|usage|make-admin`). A phone
  paired later by an invite can be made admin by setting the flag. An `/admin/...` API
  comes only if the app needs it. No web admin page (out of scope).
- **One seam.** A single FastAPI dependency, `current_user`, replaces `require_token`
  on every route. Nothing else reads credentials. Later, a company that wants its own
  login (Google, Microsoft, Keycloak, Authentik) is an OIDC provider that maps its
  `sub` claim to a `users` row inside that dependency, with no change anywhere else.

### 2. Data belongs to a user

- Add `user_id` (NOT NULL, indexed, foreign key) to `sessions`, `error_log`,
  `learner_facts`, `turn_metrics`, `claude_calls` and `feedback` (its free text is personal
  data: it is in the export and the erase). `turns` and `corrections` belong
  to a session and reach the user through it. `error_log` and `learner_facts` get
  composite primary keys `(user_id, pattern)` and `(user_id, key)`.
- Every `Store` method takes the user. There is no query without a user filter except
  the admin ones, which are named as such and live in one module.
- A session id from another user answers **404**, the same as a missing one, so ids
  leak nothing.
- **A cross-user test is mandatory** and part of the definition of done: it creates
  users A and B, then calls every route with B's token and A's ids and ids that never
  existed, and asserts that nothing of A is readable, writable or countable. It
  enumerates the routes from the app, so a new route without a case fails the test.
- `GET /stats`, the streak, focus areas, memory and the summary are per user. The
  `/metrics/performance` and `/metrics/cost` views become admin-only and gain a
  `user_id` filter and a per-user breakdown, so a slow or expensive person stands out.

### 3. Profile

One row per user in `user_profiles`; the fields the tutor can act on come first:

| Field | Values | Used for |
|---|---|---|
| `display_name` | text | greeting, Home avatar initial |
| `tutor_name` | 1 to 20 letters (today's rule) | tutor persona |
| `level` | beginner, intermediate, advanced (self-rated, refined by the tutor later) | difficulty of questions and corrections |
| `strictness` | gentle, normal, strict | how many corrections per turn (1, 2, 2 with a drill) |
| `goals` | short text or tags (interview, work calls, travel) | topics, role-plays |
| `job_domain` | short text | vocabulary and scenarios |
| `native_language` | text | which mistakes to expect, how to explain |
| `interests` | up to 10 short tags | small talk topics |
| `daily_target_minutes` | 5 to 60 | the Home progress ring |
| `consent_version`, `consent_at`, `adult_confirmed_at` | | consent record |

The profile is sent to Claude as part of the cached system prefix, next to the learned
facts that exist today (`learner_facts`, written by the tutor from sessions). The
person edits the profile in the app (`GET/PUT /me`); the learned facts stay the tutor's
notes, and the person can see and delete each one (`GET /me/facts`,
`DELETE /me/facts/{key}`). Changing a field changes the prefix,
so the next turn of that user writes the cache once; that is acceptable.

The free-text fields (`display_name`, `goals`, `job_domain`, `interests`) are typed by a
person and then reach Claude. They only affect that person's own sessions, so the risk
is small, but: each field is limited to 200 characters (`display_name` 50; interests 10
tags of 30), control characters are stripped on save, and the prompt presents them as
quoted data under a heading such as "What the learner wrote about themselves", never as
instructions.

### 4. Privacy defaults

- **Raw audio is not kept.** The recording is deleted as soon as the transcript and the
  speaking measures are saved (setting `KEEP_AUDIO_DAYS`, default 0, to keep recordings
  for debugging; if raised, the consent text must say so). Open point: the v0.2
  pronunciation feature needs the audio of the current session; it may keep the files
  until `/end` and delete them then. That decision belongs in its own ADR.
- **Consent first.** Before the first recording the app shows a plain-language notice
  (what is recorded, that text is sent to Anthropic's API, that audio is deleted, how
  to export or delete) with an "I am 18 or older" confirmation. `POST /me/consent`
  stores the version and time; turns are refused (403 `consent_required`) until then.
  Beta users are **18+ only**. **Rollout order:** the app's consent screen ships before
  the server starts enforcing consent, and the multi-user migration marks the owner as already
  consented (version 0, the owner wrote the app), so the app on the owner's phone today
  does not lock itself out. Enforcement is a setting (`REQUIRE_CONSENT`) turned on after
  the new app is installed.
- **Export and erase.** `GET /me/export` returns one JSON file: profile, sessions,
  turns, corrections, learned facts, error log, stats. `DELETE /me` removes the user
  and every row and file that belongs to them in one transaction, and revokes the
  tokens. **Backups are not touched:** today `docs/deploy.md` describes only a manual
  `tar` backup with no schedule or retention, so the consent text says "backups are kept
  until the operator deletes them". A backup schedule with a fixed retention (for
  example 14 days, encrypted) is a child issue; once it exists the text can name that
  period.
- **Logs and metrics hold no transcripts and no tokens.** (True today; a test greps the
  log output of a full session.) Metrics rows carry `user_id` and are deleted with the
  user.
- **Encryption and transport.** HTTPS only (already so), full-disk encryption on the
  host where the provider offers it, backups encrypted before they leave the machine.
- **Cost guard.** `USER_DAILY_TURN_LIMIT` (default 200 turns, setting) answers 429
  `daily_limit` so one person cannot run up the bill. The day is the learner's own
  (their time zone, as for the streak), and only completed turns count, so a failed
  retry does not use up the allowance. The admin can set the limit per user. The app
  needs a message for `daily_limit`.

### 5. Migration from today's single user

One Alembic migration, the next one after the feedback table (0010 when this was written;
numbers shift if another migration lands first). It runs while the API is stopped, so it is the only
process using the file. It first takes a copy with SQLite's online backup API
(`sqlite3.Connection.backup`, or `VACUUM INTO`), never a plain file copy, because
recent writes can still sit in the WAL file. The copy has a timestamp in its name
(`tutor.db.before-<revision>-<UTC time>`) so a second run never overwrites it. SQLite rebuilds
tables for the primary-key change, so the copy is cheap insurance. Then:

1. creates `users`, `user_tokens`, `invites`, `user_profiles`;
2. inserts user 1, the owner, with `is_admin` set and the tutor name from `TUTOR_NAME`,
   and gives them the token **`API_TOKEN` as hashed**, so the phone that works today
   keeps working with no re-pairing; the owner is recorded as consented (see rollout
   order in section 4);
3. adds `user_id` to the five tables with the owner as the value for existing rows, then
   makes it NOT NULL and rebuilds the two composite primary keys (batch mode).

The migration test starts from a database at revision 0008 with real-looking rows and
asserts that nothing is lost and the owner sees all of it and is admin.

### 6. API changes

New: `POST /auth/redeem`, `POST /auth/logout`, `GET/PUT /me`, `POST /me/consent`,
`GET /me/export`, `DELETE /me`, `GET /me/facts`, `DELETE /me/facts/{key}` (all in the
cross-user test). Changed: every existing route is the same path and shape
but scoped to the caller. New error codes (see `server/README.md`): `consent_required`,
`daily_limit`, `invite_invalid`, `invite_expired`, `user_disabled`. Idempotency keys
(PR 83) become unique per user and session.

### 7. Android changes (for Kiran, after approval)

A first-run **Connect** screen: scan a QR code (ML Kit or CameraX, no network) or type
the code, then the consent screen, then a short profile form (name, level, goals, job).
The existing "paste token" path stays under Settings for the owner. The profile moves
into Settings. Home reads the profile for the avatar initial and the daily target.

### 8. Hosting and scale

SQLite in WAL mode is enough for 10 to 50 light users on one server: writes are short and
there are few of them. **WAL is not on today** (`store.py` only sets
`foreign_keys=ON`), so enabling it (`journal_mode=WAL`, `busy_timeout`) is part of child
issue 1; without it a writer blocks readers once there are several users. Speech-to-text on CPU is the real limit, so before the beta Jimmy
and Sam run a load test of 3 parallel sessions on the chosen server. PostgreSQL stays the
plan for later; nothing in this design depends on SQLite (no SQLite-only SQL outside the
migration helpers).

## Alternatives considered

- **An identity service (Authelia, Authentik, Keycloak).** Authelia protects web apps
  behind a proxy, which a native app is not. Authentik and Keycloak need about 2 GB
  of RAM and a second thing to run and secure. Too much for a beta of friends; the
  `current_user` seam keeps the door open.
- **JWT access tokens.** Cannot be revoked without a lookup anyway, and add key
  management. Opaque random tokens with a hash lookup do the job.
- **One database file per user.** Strong isolation, but admin views (cost, errors), the
  migrations and backups multiply by the number of users. A user filter plus the
  cross-user test is cheaper and good enough.
- **Per-user tokens written by hand in `.env`.** No revoke without a restart, and the
  typing problem stays.
- **Phone number or email sign-in.** Needs an SMS or mail provider and an abuse story.
  Invite codes need neither.

## As built (issues 108 to 110)

- The owner's `API_TOKEN` is added to `user_tokens` when the server starts (flagged
  `source=env`; a token from an earlier `API_TOKEN` is revoked), not inside the migration,
  because a migration should not read the environment. The effect is the same: the phone
  that works today keeps working, and rotating `API_TOKEN` works as before.
- `Store.for_user(id)` returns a Store that sees one person; methods that touch a person's
  data cannot be called on the unscoped Store. The admin dashboard and `/metrics/*` use
  separate `admin_*` methods.
- `user_profiles` exists with the owner marked as consented (version 0); its routes come with
  the profile and consent issues. The owner's tutor name is filled from `TUTOR_NAME`.

## As built (issues 111 to 113, 126): what the consent notice must say

The notice is the app's text (Android issue) and a lawyer checks it before any outside user.
These are the facts the server makes true; the wording has to match them, and the notice
version number goes up when any of them changes.

- **What is kept:** the text of what the learner says and the tutor answers, the tutor's
  corrections and notes (`GET /me/facts` shows them, `DELETE /me/facts/{key}` forgets one),
  the profile the learner wrote, the session topic (and any topic changes), feedback, and speed and cost numbers without any text.
- **Recordings:** deleted right after they are turned into text (`KEEP_AUDIO_DAYS=0`).
  With `KEEP_AUDIO_UNTIL_END=true` (needed by the v0.2 pronunciation check) a recording is
  kept while its session is open and deleted when the session ends, **or after 24 hours at
  most if the session is never ended**. With `KEEP_AUDIO_DAYS` above 0 it is kept that many
  days. The notice must name whichever is on, and the flag must not be turned on for
  outside users until the notice says so (issue 131).
- **Sent to Anthropic:** the text of the conversation (not the audio), and in the same prompt the
  profile free text the learner wrote, the session topic and the tutor's saved notes. What Anthropic keeps
  and for how long is unverified here; check it before the notice is final.
- **Export and erase:** `GET /me/export` (one JSON file) and `DELETE /me` (rows, tokens and
  recordings at once).
- **Backups:** encrypted, nightly, kept `BACKUP_KEEP_DAYS` (default 14) days, and without
  recordings. An erased person leaves the backups when their files expire, so the notice
  says "up to 14 days", or the longer period if the host's own volume backups (Railway)
  are kept longer.
- **Who can see what (notice 2, 0.1.1):** "The person who runs Lilibo can see your practice
  numbers, the types of mistakes you repeat, and any feedback you send. Their admin page doesn't
  show what you say in your sessions." The admin People page shows only numbers, dates, mistake
  type names and feedback text (docs/admin.md), so this line stays true while that rule holds.
  The same words are in the app (`consent_operator`, PR 248).
- **What Lilibo keeps (notice 3, 0.1.1, #261):** the consent page and Settings > "What Lilibo
  keeps" list ten kinds of data, each with who sees it (only you, or also the person who runs
  Lilibo, as numbers and kinds). The ten kinds and their words live in one place,
  `server/app/keeps.py`, served by `GET /me/keeps`; `tests/test_keeps.py` fails when a table or
  a column of the turns is not classified there, so stored data cannot be added without being
  listed. Notice 3 also covers the length of each answer in seconds. `CONSENT_VERSION` is 3:
  people on notice 1 or 2 are asked again; the owner (recorded as 0) is never asked. The 0.1.1
  app with the notice 3 text must be installed before a server that requires 3 is deployed,
  and the server's `.env` must not pin `CONSENT_VERSION`.
  "Deleted right away" for the voice is true only while `KEEP_AUDIO_DAYS` is 0 and
  `KEEP_AUDIO_UNTIL_END` is off. When v0.2 pronunciation turns either on, the wording of the
  "Your voice" item and `CONSENT_VERSION` change in the same PR (also noted in docs/deploy.md).
  The backup number in the last line comes from `BACKUP_KEEP_DAYS`.
- **Saying the name (#277, #278):** a new or changed name is letters of any script, 1 to 40
  characters (names saved earlier stay). The voice reads English letters only, so the person can
  give "How do you say it?" in English letters (`name_sound`, checked by `POST /me/name/speak`,
  audio not stored); with none, a plain English name is spoken as it is, any other name is left
  out. The name never goes to Claude: our code puts "Hi Asha," in front of the opening line
  after Claude wrote it, and the stored line has no name, so the history Claude sees has none.
- **Limits:** 18 or older only; at most `USER_DAILY_TURN_LIMIT` (200) turns a day.

## Consequences

- Easier: adding a tester takes one command and one QR scan; one lost phone is one
  revoked token; cost and speed are visible per person; personalised prompts become
  possible; erasure is one call.
- Harder: every query carries a user; the migration rebuilds two tables; the app gains
  three screens; support questions ("which user was that?") now exist.
- Order matters: child issues 1, 2 and 3 cannot merge alone, because after `current_user`
  and the `user_id` columns land, an unscoped query would show the owner's data to
  everyone. They land together in one PR (or behind a flag) with the cross-user test in
  the same PR.
- Risk: a missing user filter leaks data. The enumerating cross-user test is the
  safeguard and must stay green in CI.
- To revisit: OIDC for company customers; PostgreSQL when SQLite writes become a
  bottleneck; whether pronunciation needs recordings kept longer; a web admin page.

## Decided at the planning meeting (13 Dec 2026)

Notes: `research/Planning meeting decisions - 13 Dec 2026.md`.

- Jithin uses the app alone first. There is no friends stage. After that comes a quiet
  public beta of about 20 strangers, with a feedback form.
- **Accounts: this ADR's approach** (invite codes with QR, a profile per user, `user_id`
  on all data, hashed tokens, export and delete). It is built before the beta and is not
  needed for personal use, so child issues 1 to 6 are not on the v0.1.0 path.
- **Hosting: Railway, Singapore region.** Move to a Google Cloud Mumbai VM only if
  measured reply delay is too slow (the per-turn timings from PR 80 provide the data).
  Section 8 applies: one SQLite file on one volume, so one API instance (no horizontal
  scaling), and the migration in section 5 runs on a stopped service. The deploy steps
  are in `docs/deploy-railway.md`.
- **Legal check:** a paid one-hour review of the consent notice before any outside user
  joins. Divya drafts the notice.
- Pre-checks that remain open are below. The company offer is parked until after the beta.

## Open questions

Answered by the meeting: where the beta runs (Railway) and 18+ (see below).

1. **Consent text:** what it says about Anthropic's data retention is unverified; check
   Anthropic's current terms before the notice makes any claim (Divya, then the lawyer).
2. **Audio default:** delete at once (recommended) or keep a few days for debugging?
   Needs Jithin's answer before child issue 5.
3. **Invite lifetime** 7 days and **daily limit** 200 turns: acceptable defaults? With
   about 20 beta users, 200 turns a day is generous; Jithin may want a lower cap.
4. **18+ only** for the beta: assumed (strangers, no age check beyond the confirmation);
   the lawyer may want a different wording.
5. **Thresholds** for "comfortable" and "too slow" (Jithin with Divya). Not an ADR
   matter, but the hosting move depends on the second one. Sam proposal: median time to
   first sound under 4 s and 95th percentile under 8 s on the phone, from
   `/metrics/performance`.
6. **Backup schedule** on Railway (volume backups or a nightly export): decided in child
   issue 5b once the host is running.

## Proposed child issues (for Anjali, after approval)

1. Server: `users` (with `is_admin`), tokens, invites, `current_user`, `/auth/redeem`
   with atomic redeem and rate limit, admin CLI, enable WAL and `busy_timeout`.
2. Server: the multi-user migration (online-backup copy, owner user, `user_id` columns, composite
   keys) with test.
3. Server: scope every `Store` method and route by user, with the cross-user test.
   Issues 1 to 3 land in one PR or behind a flag.
4. Server: profile table, `GET/PUT /me`, profile in the prompts.
5. Server: consent, export, delete, learned-facts routes, audio deletion, daily limit,
   per-user metrics. Today the server saves raw audio under `data/audio/<session>/`;
   deleting it after transcription and on `DELETE /me` is part of this issue.
   (5b) Ops: backup schedule with retention and encryption (`docs/deploy.md`).
6. Android: Connect screen with QR scan, consent screen, profile form.
7. Load test of 3 parallel sessions (Jimmy and Sam).
