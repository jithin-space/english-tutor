#!/usr/bin/env bash
# End-to-end check against a running server: start a session, take a turn,
# end the session, and print how long each step took.
#
# Usage: API_TOKEN=... scripts/smoke.sh [BASE_URL] [WAV_FILE]
#   BASE_URL defaults to http://127.0.0.1:8000
#   Without WAV_FILE, a typed turn is sent (skips speech-to-text).
set -euo pipefail

BASE_URL="${1:-http://127.0.0.1:8000}"
WAV_FILE="${2:-}"
: "${API_TOKEN:?Set API_TOKEN}"
command -v jq >/dev/null || { echo "Please install jq"; exit 1; }

# The token is passed through a file descriptor so it never shows up in `ps`.
call() {  # call <label> <curl args...>; prints the body, logs status and time
  local label="$1"; shift
  local out status seconds
  out=$(mktemp)
  read -r status seconds < <(
    curl -sS -o "$out" -w '%{http_code} %{time_total}\n' \
      -H @<(printf 'Authorization: Bearer %s\n' "$API_TOKEN") "$@"
  )
  printf '%-8s HTTP %s in %ss\n' "$label" "$status" "$seconds" >&2
  [[ "$status" == 2* ]] || { cat "$out" >&2; rm -f "$out"; exit 1; }
  cat "$out"; rm -f "$out"
}

if ! curl -fsS "$BASE_URL/health" >/dev/null; then
  echo "health   FAILED: is the server running at $BASE_URL?" >&2
  exit 1
fi
echo "health   ok" >&2

session=$(call start -X POST "$BASE_URL/sessions")
sid=$(jq -r .session_id <<<"$session")
echo "greeting: $(jq -r .greeting <<<"$session") (audio: $(jq -r .audio_format <<<"$session"))"

if [[ -n "$WAV_FILE" ]]; then
  turn=$(call turn -F "audio=@${WAV_FILE};type=audio/wav" "$BASE_URL/sessions/$sid/turns")
else
  turn=$(call turn -F "text=Yesterday I go to office and meet my manager about new project." \
    "$BASE_URL/sessions/$sid/turns")
fi
jq '{transcript, reply, corrections, audio_format}' <<<"$turn"

# Streamed turn: checks the line sequence. To see whether a proxy buffers, run the same
# curl by hand with -N and watch whether the lines appear one by one.
stream_types=$(curl -fsSN -F "text=Yesterday I go to office again." \
  -H @<(printf 'Authorization: Bearer %s\n' "$API_TOKEN") "$BASE_URL/sessions/$sid/turns/stream" |
  jq -r .type | paste -sd, -)
echo "stream   $stream_types" >&2
# turn,audio_error is allowed: the plain turn above also tolerates a speech engine that is down.
[[ "$stream_types" == turn,audio*,done || "$stream_types" == turn,audio_error ]] || { echo "stream   FAILED: unexpected lines" >&2; exit 1; }

summary=$(call end -X POST "$BASE_URL/sessions/$sid/end")
jq '{summary, errors, focus_next}' <<<"$summary"
