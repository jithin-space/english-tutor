# Deploying the server

Two ways to run the Lilibo server:

- **[Run on your own computer](#run-on-your-own-computer)**: no VPS or domain
  needed. Best for development and first phone tests.
- **[Run on a VPS](#run-on-a-vps)**: always on, with HTTPS on your own domain.

## Run on your own computer

Works on any Linux, macOS or Windows (WSL 2) machine with Docker, about 4 GB of
free RAM and 10 GB of disk. The steps below are for **Debian** (12 or later).

**1. Install Docker Engine from Docker's Debian repository** (once):

```sh
sudo apt-get update
sudo apt-get install -y ca-certificates curl jq
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/debian/gpg -o /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] \
  https://download.docker.com/linux/debian $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker "$USER"     # then log out and back in
docker run --rm hello-world         # check
```

(Debian's own `docker.io` package works too, but its Compose v2 plugin may be
missing or older.)

**2. Choose the Whisper model.** Speech-to-text runs on the CPU. With 16 GB of
RAM any English model fits; the trade-off is speed:

| `WHISPER_MODEL` | RAM (int8) | Speed on a laptop CPU | Use when |
|---|---|---|---|
| `base.en` | ~0.5 GB | fastest | testing the loop |
| `small.en` (default) | ~1 GB | ~1–3 s per short turn | daily practice |
| `medium.en` | ~2.5 GB | about 2–3× slower than small | accuracy matters more than speed |

Kokoro (the voice) needs about 1–2 GB more. Measure your own timings with
`scripts/smoke.sh` and a real recording; numbers depend on the CPU.

**3. Get a Claude API key.** Sign in at <https://console.anthropic.com>, add
credit under *Billing* (a few dollars is plenty for testing), then create a key
under *API keys*. Paste it into `.env` yourself in the next step; never send it
in a chat, issue or commit.

**4. Install and start:**

```sh
git clone https://github.com/jithin-space/english-tutor.git
cd english-tutor/server
cp .env.example .env
sed -i "s/^API_TOKEN=$/API_TOKEN=$(openssl rand -hex 32)/" .env
nano .env                # paste ANTHROPIC_API_KEY; CLAUDE_MODEL=claude-sonnet-5-5 costs less while testing
docker compose up -d --build
API_TOKEN=$(grep '^API_TOKEN=' .env | cut -d= -f2) scripts/smoke.sh   # checks http://127.0.0.1:8000
```

The first build and start take a while: the voice image is large. The smoke
test saves a short practice session, so the tutor may mention it in your first
real greeting.

The first spoken turn also downloads the Whisper model (about 0.5 GB for
`small.en`) into the data volume, so it can take a minute or more. Later turns
are much faster.

Containers stop when the computer sleeps or shuts down; start them again with
`docker compose up -d`. To reach the server from your phone, use Tailscale (Option A), then
[install the app](#install-the-app-on-the-phone).

### Option A: Tailscale (recommended)

[Tailscale](https://tailscale.com) is a free private network between your
devices (its clients are open source; Headscale is a self-hosted
coordination server if you prefer). The phone works on any network, not
only at home, and gets real HTTPS.

1. Install Tailscale on the computer and sign in. Install the Tailscale app on
   the phone and sign in with the same account.
   ```sh
   curl -fsSL https://tailscale.com/install.sh | sh
   sudo tailscale up --operator=$USER    # see below if you also use another VPN
   tailscale status                      # lists the computer and the phone
   ```
   `--operator=$USER` lets you run `tailscale serve` later without `sudo`.
2. Share the API over HTTPS inside your tailnet only:
   ```sh
   tailscale serve --bg 8000
   ```
   The first time, it prints a link to enable Serve for your tailnet. Open it,
   **untick "Tailscale Funnel"** (Funnel would publish the tutor to the whole
   internet), and enable HTTPS. Then run the command again. Device names
   appear in the public certificate log, so pick a name you don't mind.
3. Check it:
   ```sh
   tailscale serve status     # https://<computer-name>.<tailnet>.ts.net (tailnet only)
   tailscale funnel status    # must not say "Funnel on"
   ```
4. In the app's settings use that `https://…ts.net` address and your
   `API_TOKEN`.

The API is still bound to `127.0.0.1`; only devices in your tailnet can reach
it. Stop sharing with `tailscale serve --https=443 off`.

#### If you already use another WireGuard VPN (NetBird, a company VPN)

NetBird and Tailscale both take addresses from `100.64.0.0/10`. They can run
side by side, but two Tailscale defaults can break the other VPN:

- Its firewall rules drop traffic from `100.64.0.0/10` that does not arrive
  through Tailscale, which cuts off the other VPN's peers.
- It takes over `/etc/resolv.conf`, which replaces the company DNS.

First see which range the other VPN uses (NetBird's interface is `wt0`):

```sh
ip -brief addr | grep -E 'wt0|wg|tailscale'
ip route | grep '^100\.'
```

Then start Tailscale without those two features (or apply them later with
`sudo tailscale set ...` and the same flags):

```sh
sudo tailscale up --operator=$USER --netfilter-mode=off --accept-dns=false
```

This is safe here because the API listens on `127.0.0.1` only. Check that the
other VPN still works (`netbird status`, and open a company site). If a phone or
computer gets a Tailscale address inside the other VPN's range, change it under
*Machines* in the Tailscale admin console. `sudo tailscale down` undoes
everything at once.

With `--accept-dns=false` the computer itself cannot resolve `*.ts.net` names
(the phone still can). To test from the computer, pass the Tailscale address:

```sh
curl --resolve <computer-name>.<tailnet>.ts.net:443:$(tailscale ip -4) \
  https://<computer-name>.<tailnet>.ts.net/health
```

### Install the app on the phone

1. Get the APK: a tagged release from the repository's *Releases* page, or the
   `lilibo-debug-apk` artifact of the latest *Android* workflow run on
   `main` (`gh run download <run-id> -n lilibo-debug-apk`).
2. Copy it to the phone. One way is to share it over the tailnet for a few
   minutes (port proxies need no `sudo` once you are the operator):
   ```sh
   mkdir -p /tmp/tutor-share && cp app-debug.apk /tmp/tutor-share/lilibo.apk
   python3 -m http.server 8090 --bind 127.0.0.1 --directory /tmp/tutor-share &
   tailscale serve --bg --https=8443 8090
   # on the phone: https://<computer-name>.<tailnet>.ts.net:8443/lilibo.apk
   tailscale serve --https=8443 off && pkill -f "http.server 8090" && rm -r /tmp/tutor-share   # afterwards
   ```
   Put only the files you mean to share in that folder.
3. Open the APK on the phone and allow "Install unknown apps" for the browser
   when Android asks.
   Each CI debug APK is signed with a different key, so to update you must
   uninstall the old app first, which clears the server address and token.
4. In the app's settings enter the `https://…ts.net` address and the
   `API_TOKEN` from `.env`. Keep the Tailscale app connected on the phone.
5. Start a session, hold the button to talk, and end the session to see the
   summary.

### Option B: home Wi-Fi only (not supported by the app)

The Android app talks to the server over HTTPS only, so a plain
`http://192.168.x.x:8000` address on your Wi-Fi does not work with it. Use
Tailscale (above) for the phone. `API_BIND` can still expose the API on your
LAN for testing with `curl` from another computer; note that Docker bypasses
ufw for published ports, so the port is then open to every device on that
network.

## Run on a VPS

All commands in this section run on the VPS unless noted.

### What you need

- A VPS with Debian 12 or 13 / Ubuntu 24.04 (or similar), **4 GB RAM or more**
  (faster-whisper `small.en` plus Kokoro on CPU), about 10 GB free disk.
- A domain or subdomain (for example `tutor.example.org`) with an A/AAAA
  record pointing at the VPS.
- A Claude API key from <https://console.anthropic.com>.

### 1. Prepare the server (once)

```sh
# Docker Engine and the Compose plugin. The convenience script is quickest;
# for a production server you may prefer Docker's apt repository:
# https://docs.docker.com/engine/install/debian/ (or .../ubuntu/)
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker "$USER"        # log out and back in afterwards
sudo systemctl enable --now docker     # containers come back after a reboot

# Firewall: SSH plus HTTP/HTTPS for Caddy only
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443
sudo ufw enable
```

The API container listens on `127.0.0.1:8000` only; Caddy is the single
public entry point.

Note: Docker writes its own iptables rules, so a port published as
`"8000:8000"` would be reachable from the internet **even if ufw blocks it**.
That is why the API is published as `127.0.0.1:8000:8000`; keep it that way
and only publish 80/443 (Caddy) publicly.

### 2. Install the app

```sh
git clone https://github.com/jithin-space/english-tutor.git
cd english-tutor/server
cp .env.example .env
chmod 600 .env
```

Edit `.env`:

| Variable | Value |
|---|---|
| `API_DOMAIN` | your domain, e.g. `tutor.example.org` |
| `API_TOKEN` | output of `openssl rand -hex 32` |
| `ANTHROPIC_API_KEY` | your Claude API key |
| `CLAUDE_MODEL` | `claude-opus-5-5` (best) or `claude-sonnet-5-5` / `claude-haiku-5-5` (cheaper) |

Never commit `.env` or paste its values into chat or issues.

### 3. Start

```sh
docker compose --profile https up -d --build
docker compose ps                      # api, kokoro and caddy should be "running"
docker compose logs -f api             # Ctrl-C to stop following
```

Caddy gets the HTTPS certificate on first start; this needs ports 80 and 443
reachable and DNS already pointing at the VPS. The first turn is slow while
the Whisper model downloads into the data volume.

### 4. Check it end to end

```sh
export API_TOKEN=...                   # the value from .env
scripts/smoke.sh https://tutor.example.org            # typed turn
scripts/smoke.sh https://tutor.example.org turn.wav   # spoken turn (16 kHz mono WAV)
```

The script prints the HTTP status and time of each step: record the turn
latency on the deployment issue.

### Update to the latest version

```sh
cd english-tutor && git pull
cd server && docker compose --profile https up -d --build
```

Database migrations run automatically when the API starts.

### Back up and restore data

These work the same on your own computer. All learner data is in the
`tutor-data` volume.

```sh
# Back up (from english-tutor/server). The volume is english-tutor_tutor-data.
docker compose stop api
docker run --rm -v english-tutor_tutor-data:/data -v "$PWD":/backup alpine \
  tar czf /backup/tutor-data-$(date +%F).tar.gz -C /data --exclude=./models .
docker compose start api

# Restore
docker compose stop api
docker run --rm -v english-tutor_tutor-data:/data -v "$PWD":/backup alpine \
  sh -c 'rm -rf /data/* && tar xzf /backup/tutor-data-YYYY-MM-DD.tar.gz -C /data && chown -R 1000:1000 /data'
docker compose start api
```

Copy backups off the VPS (for example with `scp` or `rsync`).

**What a manual backup contains:** the SQLite database (session transcripts,
corrections, the error log, and the learner profile, which can mention other
people by name, such as colleagues or family, and upcoming events) and the raw
voice recordings. Treat backups as personal data: store them encrypted (for
example `gpg -c` or an encrypted disk) and delete old ones you no longer need.

### Nightly encrypted backups

The server makes one backup every night and keeps the last 14 days. Each is SQLite's online
backup of `tutor.db` (safe while the server runs, checked with `PRAGMA integrity_check`),
encrypted with your key before it is written, so the files hold nothing readable.

The privacy notice tells people that erased data leaves **all** backups within a number of days: it is
`BACKUP_KEEP_DAYS` plus 21, which covers the host's disk snapshots (Google Cloud keeps them 14 days,
plus up to 3 more in the Recycle Bin), so 35 days with the default 14. If you change the snapshot
retention, change `HOST_SNAPSHOT_EXTRA_DAYS` in `server/app/keeps.py` too.

1. Make a key and put it in `.env` as `BACKUP_KEY`:
   `docker compose run --rm api python -m app.backup keygen`
2. **Keep a copy of the key somewhere else** (a password manager). Without it a backup cannot
   be read, and the key must not live only on the server it protects.
3. Optional in `.env`: `BACKUP_KEEP_DAYS=14` (1 to 365), `BACKUP_HOUR_UTC=21` (the hour, UTC;
   21 is 02:30 in India), `BACKUP_DIR` (default `/app/data/backups`).
4. `docker compose up -d api`. The log says "BACKUP_KEY is not set" if backups are off.

Files are `tutor-YYYYMMDDTHHMMSSZ.db.enc` in `BACKUP_DIR`. Commands, inside the container:

```sh
docker compose exec api python -m app.backup run       # one backup now
docker compose exec api python -m app.backup list
docker compose exec api python -m app.backup restore /app/data/backups/FILE.db.enc --to /app/data/restored.db
```

**Restore (tested; the database in the test had 3,000 turns and took under a second to
back up and to restore):**

1. `docker compose stop api`
2. Decrypt into a new file (it never overwrites):
   `docker compose run --rm api python -m app.backup restore /app/data/backups/FILE.db.enc --to /app/data/restored.db`
3. Put it in place: `docker compose run --rm api sh -c 'cd /app/data && mv tutor.db tutor.db.broken && rm -f tutor.db-wal tutor.db-shm && mv restored.db tutor.db'`
4. `docker compose start api`, then `docker compose exec api python -m app.admin list`
   to see the people. Turns after the backup are lost.

The encrypted files are safe to copy off the machine (`scp`, `rsync`, a cloud drive). The
backup folder sits on the same volume as the database, so copy it off if you want protection
against losing the machine itself. Voice recordings are not in these backups.

**For the consent text:** a person who is erased (#112) disappears from the database at once
and from every backup when its file is deleted, which is at most `BACKUP_KEEP_DAYS` (14) days
later. The same holds for any copy you made off the machine: delete those copies on the
same schedule.

### Recordings and the consent notice

By default a recording is deleted right after it is turned into text. Two settings change
that, and **each one must be written in the consent notice before anyone but the owner uses
the server** (ADR 0007, "what the consent notice must say"):

Notice 3 says the voice is "deleted right away". Turning either setting on makes that false:
change the "Your voice" item in `server/app/keeps.py` and raise `CONSENT_VERSION` in the same PR.

- `KEEP_AUDIO_UNTIL_END=true`: recordings stay while a session is open and are deleted when
  it ends, or after at most **24 hours** if it is never ended. Turn it on only with the v0.2
  pronunciation check.
- `KEEP_AUDIO_DAYS=N`: recordings stay N days.

The nightly backups never contain recordings. Check `find data/audio -type f` after changing
these (or after the first update that has this rule): old files with no database row are
only removed automatically in the until-end mode.

### The spoken guide of the onboarding pages

The sign-in and welcome pages can read themselves aloud (`GET /guide/{key}`, `POST /guide/consent`).
The lines are fixed text, so each clip is made once by the voice and kept in `data/guide/`; nothing
of a person is stored there. A new `TTS_VOICE` or `TTS_SPEED` makes new files by itself; the old
files can be deleted. These two routes are public (the pages come before sign-in); the consent
clip is limited to 10 new texts a day per address, and the folder keeps at most 300 clips (the
oldest are deleted first).

### Accounts: people, phones and invite codes

Everyone has their own data and their own token per phone (ADR 0007). Your `API_TOKEN` is the
owner's token and the admin's, so your own phone keeps working. Run the commands inside the
api container.

The owner's phone joins with your `API_TOKEN` instead of an invite: on the first page of the app, tap the
small "Lilibo <version>" line at the bottom seven times in a row. The access-token page opens (learners never
see a link to it).

```sh
docker compose exec api python -m app.admin invite "Asha" --server https://tutor.example.org
docker compose exec api python -m app.admin invite --user 2 --server https://tutor.example.org  # another phone
docker compose exec api python -m app.admin list
docker compose exec api python -m app.admin disable 2          # --enable to undo
docker compose exec api python -m app.admin make-admin 2       # --remove to undo
docker compose exec api python -m app.admin usage --days 30    # turns, speed and cost per person
```

`invite` prints the code once, a link and a QR code. The person scans it in the app (or types
the code); it works once and for `INVITE_DAYS`. On Railway use `railway ssh` instead of
`docker compose exec`.

`invite` also prints a second link to send by mail or chat:
`https://<server>/join#server=...&code=...`. It opens a small page of this server
(`GET /join`, no sign-in) with an "Open Lilibo" button; the tap opens the app, which asks for
its own confirmation. The code is after the `#`, so it is never sent to the server, a proxy
or a log, and the page loads nothing from other sites. The proxy must pass `/join` and
`/join.js` through (Caddy in this kit does).

### Accounts migration (the first start after updating)

The update that adds accounts changes the database (migration 0011). Do it like this:

1. Stop the API: `docker compose stop api`.
2. Back up the data (the commands above). The migration also takes its own copy,
   `tutor.db.before-0011-<time>` next to `tutor.db`, using SQLite's online backup; it is
   only made when there is data, and never overwritten.
3. Start: `docker compose up -d api`. The migration runs and the owner becomes user 1,
   an admin, holding everything that existed. Your phone needs no change.
4. Check: `docker compose exec api python -m app.admin list` shows the Owner.

To go back, there is no downgrade (other people's data would merge into one): stop the API,
copy `tutor.db.before-0011-<time>` over `tutor.db` (delete `tutor.db-wal` and `tutor.db-shm`),
and start the older version.

**Backups and WAL.** The database now runs in WAL mode, so a `tar` of a running server's
volume can miss recent writes. Stop the API first (as above), or use
`python -c "import sqlite3; s=sqlite3.connect('tutor.db'); d=sqlite3.connect('copy.db'); s.backup(d)"`
(the `sqlite3` program is not in the image, Python is).

The copy `tutor.db.before-0011-<time>` holds all personal data and is never deleted by the
server. Remove it once you have confirmed the update works. Until then it counts as a backup
when you write the consent text.

### Rotate the API token

1. Generate a new one: `openssl rand -hex 32`.
2. Put it in `.env` as `API_TOKEN`.
3. `docker compose up -d api` (recreates the container with the new value).
4. Update the token in the Android app's settings. The old token stops working at once
   (it is the owner's token; phones paired with an invite code keep theirs).

The same steps work for a new `ANTHROPIC_API_KEY`.

## Troubleshooting

| Symptom | Check |
|---|---|
| API exits at start with "API_TOKEN looks like a placeholder" | Set a real token in `.env` |
| 503 "The tutor is unavailable" | `ANTHROPIC_API_KEY`, account credit, `docker compose logs api` |
| 503 and the log shows `Claude API error: APIConnectionError` while the host has internet | The container cannot resolve names (a VPN such as NetBird rewrote the host's DNS). Set `API_DNS_1` / `API_DNS_2` in `.env`, then `docker compose up -d --force-recreate api` |
| `docker compose up --build` fails in `pip install` with `ReadTimeoutError` to pypi.org, while the host's own `curl` and `pip` work (even with `docker build --network host`) | The image's OpenSSL 3.5 sends a large post-quantum TLS hello that some networks drop. Opt in to classic key groups for the `pip install` step only: put `PIP_TLS_GROUPS=X25519:secp256r1` in `.env` (or `docker build --build-arg PIP_TLS_GROUPS=X25519:secp256r1 .`) and rebuild. Leave it unset elsewhere; the runtime is not changed. Found on the laptop on 16 Dec |
| Replies have no audio | `docker compose logs kokoro` |
| No HTTPS certificate | DNS points at the VPS; ports 80/443 open; `docker compose logs caddy` |
| Slow turns | Try `WHISPER_MODEL=base.en`, or a GPU host with `WHISPER_DEVICE=cuda` |
| Every spoken turn returns 503; the log shows `unexpected keyword argument 'metadata_errors'` | PyAV 19 is installed; pull the latest code and `docker compose up -d --build` (the `stt` extra caps it) |
| App: "Could not reach the server" or "The server took too long to answer" on the first spoken turn | The Whisper model is still downloading or loading; wait a minute and tap Retry; check `docker compose logs api` |
| App: "server unavailable" | `docker compose ps`, then `docker compose logs api` for the error |
| Phone cannot reach the `ts.net` address | Tailscale connected on the phone; `tailscale serve status` on the computer; containers running |
| Company VPN or DNS stops working after installing Tailscale | `sudo tailscale set --netfilter-mode=off --accept-dns=false`; see [the VPN section](#if-you-already-use-another-wireguard-vpn-netbird-a-company-vpn) |
