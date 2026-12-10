# Deploying the server

How to run the English Tutor server on a Linux VPS with Docker Compose and HTTPS.
All commands run on the VPS unless noted.

## What you need

- A VPS with Debian 12 / Ubuntu 24.04 (or similar), **4 GB RAM or more**
  (faster-whisper `small.en` plus Kokoro on CPU), about 10 GB free disk.
- A domain or subdomain (for example `tutor.example.org`) with an A/AAAA
  record pointing at the VPS.
- A Claude API key from <https://console.anthropic.com>.

## 1. Prepare the server (once)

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

## 2. Install the app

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

## 3. Start

```sh
docker compose --profile https up -d --build
docker compose ps                      # api, kokoro and caddy should be "running"
docker compose logs -f api             # Ctrl-C to stop following
```

Caddy gets the HTTPS certificate on first start; this needs ports 80 and 443
reachable and DNS already pointing at the VPS. The first turn is slow while
the Whisper model downloads into the data volume.

## 4. Check it end to end

```sh
export API_TOKEN=...                   # the value from .env
scripts/smoke.sh https://tutor.example.org            # typed turn
scripts/smoke.sh https://tutor.example.org turn.wav   # spoken turn (16 kHz mono WAV)
```

The script prints the HTTP status and time of each step: record the turn
latency on the deployment issue.

## Update to the latest version

```sh
cd english-tutor && git pull
cd server && docker compose --profile https up -d --build
```

Database migrations run automatically when the API starts.

## Back up and restore data

All learner data (SQLite database, recordings, Whisper models) is in the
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

## Rotate the API token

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
