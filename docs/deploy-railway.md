# Deploying on Railway (Singapore)

Decided at the planning meeting on 13 Dec 2026 (ADR 0007): the server runs on Railway in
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
   | `CLAUDE_MODEL` | `claude-sonnet-5-5` (what the laptop runs; see `.env.example`) |
   | `TTS_URL` | `http://kokoro.railway.internal:8880` |
   | `PORT` | `8000` (the image listens on 8000) |
   | `LEARNER_TIMEZONE` | `Asia/Kolkata` |
   | `WHISPER_MODEL`, `WHISPER_DEVICE`, `WHISPER_COMPUTE_TYPE` | `small.en`, `cpu`, `int8` |
   | `CLAUDE_PRICE_INPUT`, `_CACHE_READ`, `_CACHE_WRITE`, `_OUTPUT` | values from `server/.env.example`, for `/metrics/cost` |

   `DATA_DIR` stays the default (`data`, which is `/app/data` in the image).
6. **Public domain for `api`.** Generate a Railway domain (Settings, Networking) or add
   your own. Railway terminates HTTPS, so the Caddy profile in `docker-compose.yml` is not
   used. The Android app needs an `https://` address.
7. **Health check.** Set the health check path to `/health`.
8. **Check.** `curl https://<domain>/health` answers `{"status":"ok"}`. Then run
   `server/scripts/smoke.sh` against the domain and `API_TOKEN`, then one spoken turn from the
   phone. The first spoken turn is slow because it downloads the model.
9. **Phone.** In the app, Settings: server address `https://<domain>`, token `API_TOKEN`.

## Migrating the laptop's data (optional)

The laptop's learner data (`tutor-data` volume) holds Jithin's profile and history. To keep
it, stop the laptop stack, copy `tutor.db` with SQLite's online backup (`sqlite3 tutor.db
".backup copy.db"`), and place it as `/app/data/tutor.db` on the Railway volume before the
first start. Otherwise start fresh; the app works either way.

## Measuring reply delay

PR 80 already logs timings for every turn (upload, speech-to-text, Claude, speech, total)
and `GET /metrics/performance` shows medians and 95th percentiles for 7 and 30 days, with
the slowest sessions. Open `/metrics/performance` with the token after a few days of
practice. Proposed thresholds for "too slow" are in ADR 0007 (open question 5); they are
for Jithin to set.

## Operations

- **Logs:** Railway's service logs. The server never logs transcripts or tokens.
- **Backups:** Railway offers volume backups; check that they are on and how long they are
  kept. Backups hold personal data and count for the consent text (ADR 0007, section 4).
- **One instance only.** SQLite on one volume cannot be shared by two replicas. Do not
  scale `api` out. Redeploys stop the old instance first; expect a short gap.
- **Cost:** Railway bills by usage (memory, CPU, volume). Look at the first week's usage
  before deciding if the plan is right. Claude cost is in `GET /metrics/cost`.
