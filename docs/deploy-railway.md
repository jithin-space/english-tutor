# Deploying on Railway (Singapore)

Jithin decided at the planning meeting on 13 Dec 2026 (recorded in ADR 0007, accepted): the server runs on Railway in
the **Southeast Asia (Singapore)** region. Move to a Google Cloud Mumbai VM
(`docs/deploy.md`) only if measured reply delay is too slow.

Railway's screens and prices change, so the click paths below are from its docs of
13 Dec 2026 and the sizes are estimates from `docs/deploy.md`, not measured on Railway.
Check both on your first deploy and correct this page.

## What runs

Two services in **one project and one environment** (private networking only works
inside one):

| Service | Image | Port | Volume |
|---|---|---|---|
| `api` | built from `server/Dockerfile` | 8000 | `/app/data` |
| `kokoro` | `ghcr.io/remsky/kokoro-fastapi-cpu:v0.10.0` | 8880 | none |

Only `api` gets a public domain. `kokoro` stays private.

## Memory and disk (estimates)

- `api` loads faster-whisper. `small.en` with `int8` needs about 1 GB of RAM, `base.en`
  about 0.5 GB, `medium.en` about 2.5 GB. Add the Python app and a turn in flight: plan
  for **2 GB** on `small.en`.
- `kokoro` on CPU needs about 1 to 2 GB: plan for **2 GB**.
- The Whisper model (about 0.5 GB for `small.en`) is downloaded on the first spoken turn
  into `/app/data/models` (`HF_HOME`), so it lives on the volume and is downloaded once.
  Allow a **5 GB volume** for the database, models and short-lived audio; raise it later
  if needed.
- Speech-to-text on CPU is the slow part. Keep `small.en`, run **one replica** of `api`,
  and read the timings in `GET /metrics/performance` before changing anything.

## Steps

1. **Project and region.** Create a project. In each service's settings pick the region
   **Southeast Asia (Singapore)**. A volume follows its service's region, and moving a
   service later means migrating the volume with downtime, so choose Singapore first.
2. **`kokoro` service.** New service from the Docker image above. No public domain.
3. **`api` service.** New service from the GitHub repo `jithin-space/english-tutor`, root
   directory `server` (it has the `Dockerfile`). Do not use `docker-compose.yml`; Railway
   runs each service itself.
4. **Volume for `api`.** Add a volume mounted at `/app/data`. This is the SQLite file
   (`tutor.db`), the learner's data and the Whisper models. Without it everything is lost
   at each deploy. The image runs as uid 1000; if the volume is not writable, set the
   variable `RAILWAY_RUN_UID=0` (Railway's documented fix) rather than loosening the image.
5. **Variables for `api`** (Service, Variables). Never commit these.

   | Variable | Value |
   |---|---|
   | `API_TOKEN` | `openssl rand -hex 32` (becomes the owner's token) |
   | `ANTHROPIC_API_KEY` | your key (set as a Railway secret) |
   | `CLAUDE_MODEL` | `claude-sonnet-5-5` (what the laptop runs). `.env.example` defaults to `claude-opus-5-5`; do not copy that by accident |
   | `TTS_URL` | `http://kokoro.railway.internal:8880` |
   | `PORT` | `8000` (the image listens on 8000) |
   | `LEARNER_TIMEZONE` | `Asia/Kolkata` |
   | `WHISPER_MODEL`, `WHISPER_DEVICE`, `WHISPER_COMPUTE_TYPE` | `small.en`, `cpu`, `int8` |
   | `CLAUDE_PRICE_INPUT`, `_CACHE_READ`, `_CACHE_WRITE`, `_OUTPUT` | `2.00`, `0.10`, `2.50`, `10.00`: these are **Sonnet 5.5's** prices (the values in `.env.example`). They must match `CLAUDE_MODEL`, or `/metrics/cost` is wrong |

   Also set these for a public server (see `.env.example` and `deploy.md`):

   | Variable | Value |
   |---|---|
   | `PUBLIC_URL` | `https://<domain>` (used in invite links and QR codes) |
   | `BACKUP_KEY` | `python -c "from cryptography.fernet import Fernet; print(Fernet.generate_key().decode())"`; keep a copy outside Railway |
   | `ADMIN_ENABLED` | `true` only when you want the read-only `/admin` page; it has its own login |
   | `REQUIRE_CONSENT` | `true` before any outside user joins (after the lawyer check) |
   | `USER_DAILY_TURN_LIMIT`, `KEEP_AUDIO_DAYS` | `200`, `0` (Jithin's 15 Dec decisions) |
   | `ENABLE_API_DOCS` | `false` |

   `DATA_DIR` stays the default (`data`, which is `/app/data` in the image).
6. **Public domain for `api`.** Generate a Railway domain (Settings, Networking) or add
   your own. Railway terminates HTTPS, so the Caddy profile in `docker-compose.yml` is not
   used. The Android app needs an `https://` address.
7. **Health check.** Set the health check path to `/health`.
8. **Check.** `curl https://<domain>/health` answers `{"status":"ok"}`. Then run
   `cd server && API_TOKEN=<token> scripts/smoke.sh https://<domain>`, then one spoken
   turn from the phone. The first spoken turn is slow because it downloads the model.
9. **Streaming check.** A turn streams line by line (`POST /sessions/{id}/turns/stream`).
   Confirm the lines arrive as they are produced through Railway's proxy and not as one
   block at the end (for example `curl -N` and watch the timestamps). Caddy needed
   `flush_interval -1` for this; Railway's edge is untested. If it buffers, tell Sam.
10. **Phone.** In the app, Settings: server address `https://<domain>`, token `API_TOKEN`.

## To verify on the first deploy

- **Private networking and IPv6.** Railway's private network was IPv6-only before
  October 2025 and is dual-stack in newer environments, but some environments (for
  example PR previews) have still come up IPv6-only. Kokoro-FastAPI listens on IPv4 by
  default, so `kokoro.railway.internal:8880` may refuse connections. If it does, set
  Kokoro's host to `::`. See [private networking](https://docs.railway.com/private-networking)
  and [how it works](https://docs.railway.com/networking/private-networking/how-it-works).
- **`RAILWAY_RUN_UID=0` runs the app as root.** It works but is weaker than the image's
  non-root user. A better fix is a small entrypoint that fixes the volume's owner and
  then drops to uid 1000; this is a follow-up issue, not part of this guide.
- **Privacy.** Hosting voice-derived text and learning history at Railway in Singapore,
  plus the Anthropic API, belongs in the consent text (ADR 0007, open question 1).

## Migrating the laptop's data (optional)

The laptop's learner data (`tutor-data` volume) holds Jithin's profile and history. To keep
it, stop the laptop stack, copy `tutor.db` with SQLite's online backup (`python -c "import sqlite3; s=sqlite3.connect('tutor.db'); d=sqlite3.connect('copy.db'); s.backup(d)"`), and place it as `/app/data/tutor.db` on the Railway volume before the
first start. Copy only `tutor.db`: delete any `-wal` and `-shm` files. Railway volumes
have no upload button, so how to get the file there (a one-off `railway ssh` session, or
a temporary service with the volume attached) is to be worked out at the first deploy.
Otherwise start fresh; the app works either way.

## Measuring reply delay

PR 80 already logs timings for every turn (upload, speech-to-text, Claude, speech, total)
and `GET /metrics/performance` shows medians and 95th percentiles for 7 and 30 days, with
the slowest sessions. Open `/metrics/performance` with the token after a few days of
practice. What counts as "too slow" is for Jithin to set (with Divya); Sam's proposal is
a median time to first sound under 4 s and a 95th percentile under 8 s (ADR 0007, open
question 5).

## Operations

- **Logs:** Railway's service logs. The server never logs transcripts or tokens.
- **Backups:** two layers. (1) The server's own nightly encrypted backup (set `BACKUP_KEY`,
  see "Nightly encrypted backups" in `deploy.md`): it needs no cron, works on the volume, and
  keeps 14 days. (2) Railway's volume backups: turn them on and write down how long Railway
  keeps them, because that is the longest a person you erased can stay in a backup (ADR 0007,
  section 4); the consent text must name the longer of the two. Keep a copy of `BACKUP_KEY`
  outside Railway. Restore steps are in `deploy.md`; run them with `railway ssh` in the `api`
  service.
- **One instance only.** SQLite on one volume cannot be shared by two replicas. Do not
  scale `api` out. Redeploys stop the old instance first; expect a short gap.
- **Cost:** Railway bills by usage (memory, CPU, volume). Look at the first week's usage
  before deciding if the plan is right. Claude cost is in `GET /metrics/cost`.

## Cost, speed, rollback and what only Jithin does (Srinath, 22 Dec 2026)

**Monthly cost (Railway, from [its pricing page](https://docs.railway.com/pricing/plans), 22 Dec 2026).**
Hobby is $5 a month with $5 of usage included. Usage: RAM $10 per GB-month, CPU $20 per
vCPU-month, volume $0.15 per GB-month, egress $0.05 per GB, builds free. Railway bills what a
service actually uses, so these are estimates until the first week's usage page:

| Item | Assumption | About |
|---|---|---|
| `api` RAM | 1.5 GB average billed (limit plan: 2 GB) (Whisper `small.en` stays loaded) | $15 |
| `kokoro` RAM | 1.5 GB average billed (limit plan: 2 GB) | $15 |
| CPU, both | 0.2 vCPU average, more during turns | $4 to $8 |
| Volume | 5 GB | $0.75 |
| Egress | reply audio, small for a few users | under $1 |
| Plan fee | minus $5 included credit | $0 net |
| **Total** | | **about $35 to $40 (₹3,000 to ₹3,400)** |

That is roughly three times the ₹1,099 Hostinger 4 vCPU box in Jimmy's brief, and the box
would have more CPU. Railway is chosen for no server work, not for price. Claude API cost is
separate (about $0.08 per 10-minute session). Idle RAM is the main cost; `WHISPER_MODEL=base.en`
saves about 0.5 GB but hurts corrections, so keep `small.en`.

**Will replies be fast enough?** Unknown until measured. Railway does not publish CPU models,
and a service shares a host's cores. The laptop gives 9 to 12 s per turn before streaming
(#28 phase 2 should improve it). First check: run `server/scripts/smoke.sh` and 5 real turns,
then read `GET /metrics/performance` against the targets (median first sound under 4 s, p95
under 8 s). If STT is the slow part, try `base.en` first, then the Mumbai VM from the plan.

**Restore or replace the database on Railway (the api service must not run).** Railway has
no "stop" button for a deploy that you can SSH into, and swapping `tutor.db` under a running
server leaves it on the old file. Use this order:
1. Service, Settings, Deploy: clear the health check path (a `sleep infinity` deployment never answers `/health`, so Railway would mark it failed and keep the old, running deployment live). Set Custom Start Command to `sleep infinity`. Redeploy. Per [Railway's health check docs](https://docs.railway.com/deployments/healthchecks) a new deployment replaces the old one only after it passes the check, and a live replica that keeps failing is restarted; the docs do not say how to clear the path, so the scratch test must confirm the field can be emptied. Confirm that `curl https://<domain>/health` now fails before going on; if it still answers, the old server is running and you must not swap the file.
2. `railway ssh` into `api`. Decrypt a backup (`python -m app.backup restore /app/data/backups/FILE.db.enc --to /app/data/restored.db`),
   or put the laptop copy at `/app/data/restored.db` (how to get the file there is still open and is settled in the scratch test).
3. `cd /app/data && mv tutor.db tutor.db.broken && rm -f tutor.db-wal tutor.db-shm && mv restored.db tutor.db`
4. Check ownership with `ls -l`: the file must belong to uid 1000, or to root if `RAILWAY_RUN_UID=0` is set. Fix with `chown 1000:1000 tutor.db` when needed.
5. Remove the custom start command (back to the Dockerfile's), put the health check path `/health` back, redeploy, then `python -m app.admin list` over `railway ssh`.

This has **not been tried yet**, and the data move uses the same sequence. So it is run once on a
scratch service, with a backup made on Railway (including the health-check check in step 1), and
this page is corrected with what actually happens, **before** step 4 of the move order. If the test
fails, the laptop copy is still the only real data and untouched.

**Rollback to the laptop.** The laptop `tutor.db` is never touched by the move. Going back
before the first real session on Railway loses nothing. After that the laptop copy is stale,
so going back drops every session since the move, unless you copy the Railway database back
with the steps above. Jithin should decide this within the first days, not weeks. Also: on first
start Railway's `API_TOKEN` becomes the owner token and any earlier env owner token in a
copied database is revoked (`ensure_owner_token`). Jithin must enter the new token in the app's
Settings, and the old laptop token stops working on the Railway copy (it still works on the
laptop's own database). Per-phone tokens from invites keep working. Keep the laptop stack
stopped, not deleted, for two weeks after the switch.

**Who runs what (Srinath never sees `API_TOKEN`).** Jithin runs `server/scripts/smoke.sh` and the
real turns with his own token and reads `/metrics/performance`; Srinath reads the numbers Jithin pastes
or, better, a test user: Jithin runs `railway ssh` then `python -m app.admin invite "Srinath test" --server https://<domain>`
and gives Srinath the code. That user has no owner rights, and Srinath can run turns and read his own
numbers with it. Srinath has no Railway seat. He writes exact commands, and Jithin runs them in his own
`railway` CLI session (or approves a Remote Control session on his laptop).

**Backups before beta users (required).** The server's nightly backups (`BACKUP_DIR`, default
`/app/data/backups`) sit on the same volume as the database, so losing the volume loses them. Before
any beta user joins: (1) turn on Railway volume backups for `api` and write down their retention;
(2) copy the newest encrypted backup off Railway now and then (`railway ssh`, then download);
(3) restore one backup made on Railway, using the steps above, into a scratch service.

**Monitoring.** Set a free external uptime check (for example UptimeRobot) on
`https://<domain>/health` with an email alert to Jithin. Railway's own deploy-failure
emails stay on. Weekly: look at Railway's usage page and `/metrics/performance`, and test one
backup restore into a scratch service once before beta users join.

**Move order.** 1) Jithin creates the account and sets a usage limit. 2) Deploy with a fresh
database and run the checks above. 3) Jithin practises on it for a few days. 4) Only after the scratch restore test passed and this page is corrected,
copy `tutor.db` from the laptop using the stop-first steps above (never over a running server),
enter the new token and the new `https://<domain>` address in the app's Settings, keep the laptop stack stopped as a short-term fallback.

**Only Jithin can do:**
1. Create the Railway account, add a card, choose Hobby, and set a monthly usage limit (suggest $50).
2. Approve the cost above.
3. Put `ANTHROPIC_API_KEY` and `API_TOKEN` into Railway Variables himself (Srinath must not see them), and keep `BACKUP_KEY` somewhere outside Railway.
4. Run the `railway` commands Srinath writes, from your own Railway CLI session (Srinath has no Railway seat).
5. Say when to switch, and when to stop the laptop server.
