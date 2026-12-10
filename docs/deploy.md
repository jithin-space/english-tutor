# Deploying the server

Two ways to run the English Tutor server:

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

**3. Install and start:**

```sh
git clone https://github.com/jithin-space/english-tutor.git
cd english-tutor/server
cp .env.example .env     # set API_TOKEN (openssl rand -hex 32) and ANTHROPIC_API_KEY
docker compose up -d --build
API_TOKEN=... scripts/smoke.sh          # checks http://127.0.0.1:8000 end to end
```

Containers stop when the computer sleeps or shuts down; start them again with
`docker compose up -d`. To reach the server from your phone, use Tailscale (Option A).

### Option A: Tailscale (recommended)

[Tailscale](https://tailscale.com) is a free private network between your
devices (its clients are open source; Headscale is a self-hosted
coordination server if you prefer). The phone works on any network, not
only at home, and gets real HTTPS.

1. Install Tailscale on the computer and on the phone, and sign in to both
   with the same account.
2. In the Tailscale admin console, turn on MagicDNS and HTTPS certificates
   for your tailnet (once; `tailscale serve` prints a link to this page on
   first use).
3. On the computer, share the API over HTTPS inside your tailnet only:
   ```sh
   sudo tailscale serve --bg 8000
   tailscale serve status     # shows https://<computer-name>.<tailnet>.ts.net
   ```
4. In the app's settings use that `https://…ts.net` address and your
   `API_TOKEN`.

The API is still bound to `127.0.0.1`; only devices in your tailnet can reach
it. Stop sharing with `sudo tailscale serve --https=443 off`.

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

- A VPS with Debian 12 / Ubuntu 24.04 (or similar), **4 GB RAM or more**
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

**What a backup contains:** the SQLite database (session transcripts,
corrections, the error log, and the learner profile, which can mention other
people by name, such as colleagues or family, and upcoming events) and the raw
voice recordings. Treat backups as personal data: store them encrypted (for
example `gpg -c` or an encrypted disk) and delete old ones you no longer need.

### Rotate the API token

1. Generate a new one: `openssl rand -hex 32`.
2. Put it in `.env` as `API_TOKEN`.
3. `docker compose up -d api` (recreates the container with the new value).
4. Update the token in the Android app's settings.

The same steps work for a new `ANTHROPIC_API_KEY`.

## Troubleshooting

| Symptom | Check |
|---|---|
| API exits at start with "API_TOKEN looks like a placeholder" | Set a real token in `.env` |
| 503 "The tutor is unavailable" | `ANTHROPIC_API_KEY`, account credit, `docker compose logs api` |
| Replies have no audio | `docker compose logs kokoro` |
| No HTTPS certificate | DNS points at the VPS; ports 80/443 open; `docker compose logs caddy` |
| Slow turns | Try `WHISPER_MODEL=base.en`, or a GPU host with `WHISPER_DEVICE=cuda` |
