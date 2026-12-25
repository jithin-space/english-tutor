# The /admin dashboard

A small read-only page for the maintainer: practice, speed, failed turns, cost and the latest
feedback. Design: Arjun's spec (issue #103). It never shows what the learner said.

## Turn it on

Set `ADMIN_ENABLED=true` in `.env` (on Railway, as a variable) and restart. While it is off,
every `/admin` address answers 404 as if the page did not exist.

Open `https://<your server>/admin` and sign in with `ADMIN_TOKEN` (see below). While
`ADMIN_TOKEN` is not set, the page is view-only and signs in with the same value as `API_TOKEN`. On the
laptop use `http://localhost:8000/admin` (the cookie is not `Secure` there); over plain
http on another address set `ADMIN_COOKIE_SECURE=false`.

## Keep /admin inside the tailnet while the learner routes are public

With Tailscale Funnel on, anything the app serves is public, `/admin` included. Set
`ADMIN_REQUIRE_TAILSCALE=true` and restart. `/admin` then answers 404 unless the request carries
the `Tailscale-User-Login` header. `tailscale serve` adds that header to requests from a
signed-in device on your tailnet, removes any copy a caller sends, and does not add it to Funnel
requests ([Tailscale Serve docs](https://tailscale.com/kb/1312/serve)). So you open
`https://<machine>.<tailnet>.ts.net/admin` from a device that is on your tailnet, and the
internet gets 404. The same address from outside gives 404 for `/admin`, while `/health`
and the app work. The header is the only check, so it can be trusted only if the API is reachable **only through
`tailscale serve`**. Keep `API_BIND` at its default `127.0.0.1`: with `0.0.0.0`, or when another
device on the LAN or a company VPN (NetBird) can reach port 8000, that device can send the header
itself and open `/admin`. Do not put a reverse proxy in front that forwards the header from
outside. Serve leaves the header out for tagged devices (a server signed in with a tag), so open
the admin page from a device signed in as the owner, not from a tagged server. Check it once after Funnel is on (from a phone off Wi-Fi and
Tailscale, `/admin/login` must give 404). The server logs a warning at start if `ADMIN_ENABLED`
is on and this switch is off.

## ADMIN_TOKEN, CSRF and the audit log (ADR 0008)

Set `ADMIN_TOKEN` (at least 32 random characters, different from `API_TOKEN`:
`openssl rand -hex 32`). Then it signs in to `/admin` and `API_TOKEN` no longer does, so a
phone's token cannot open the page. Pages that change things need it. Every form carries a
CSRF token tied to the signed-in session; a form without it is refused with 403. Sign-ins,
sign-outs and every action are written to the `admin_audit` table: when, the kind of action
and the user id it touched, never a name or a code.

## Add a person (needs `ADMIN_TOKEN`)

On the People page, **+ Add person**: a name (letters of any script, spaces, hyphen, apostrophe
and full stop, up to 40 characters) and an optional daily limit. A confirm window names the
person. The next screen is shown once and holds a QR code, the one-tap invite link (the
`/join` page, issue #268), **Copy link**, **Copy email text** (Divya's text, with your name,
the install link, the code and the expiry date) and **Copy code**. Nothing is sent from the
server and no email address is stored: paste the text into your own mail app. The code works
once and stops after `INVITE_DAYS` (7). It is not shown again: a reload or a second send of the
form makes nothing. Set `PUBLIC_URL` for the link and QR code; without it only the code shows.
The one small script on that page (`/admin/copy.js`, same origin, for the copy buttons) is the
only script the admin pages use. The action is written to the audit log with the user id.

## Actions on one person (needs `ADMIN_TOKEN`)

The person page has **New invite code**, **Turn off** (or **Turn on**), **Change daily limit** and
**Sign out their phone**. Every action first opens a window that names the person and says what
will happen ("Sign out Maya's phone?"); only its button does it, once (a reload or a second tap
does nothing). A new invite code ends the person's older unused codes and is shown once like in
Add person. Signing out ends every phone of that person at once (the owner's `API_TOKEN` is not
touched); they need a new invite code. The daily limit is a number, `0` for no limit, or empty
for the usual limit. Each action is written to the audit log: `invite`, `limit:<n>` or
`limit:default`, `disable`, `enable`, `signout`, with the user id and the time.

## What Lily plans for a person

The person page has a "What <name> plans" block: the focus area (words, grammar or situations,
from the priority rules), the kind of each next step (topic, role-play, fix a mistake, three words,
free talk, wording tip), the rule's own sentence for why, when the plan last changed and the days
since the last talk. A step or focus the learner added by talking shows only "chosen by the
learner": titles, topics and focus text can hold what they said, so they are never printed.

## How Lily works (on the dashboard, 7 or 30 days)

The dashboard has a "How Lily works" section with counts only, overall and per person:
opening suggestions accepted and skipped (from the answered offers of each talk), steps dropped
after 3 skips, plans changed by a rule (a plan change Lily tells the learner), and how often the
plain default greeting replaced a failed Claude call. Speed (first sound, p50 and p90), failed
turns (now with the count by stage) and cost per session already had their sections; talks extended by 5 minutes and turns refused at the hard stop (3 times the chosen length) are counted too (#188); per-person
cost is in the table. The counters live in the `lily_events` table (a kind and a time, no text,
kept `METRICS_RETENTION_DAYS` days, migration 0032).

## Weekly totals and return rate (`/admin/weeks`)

New people and active people per week (six weeks of seven days that end today), the share that
came back in the first, second and third week after joining, and a cohort table. A person counts
for a week only once that week is over. The team's own admin accounts are left out. **Download
CSV (numbers only)** gives one row per week: the week's start date and numbers, never a name.
Alerts for cost or failed-turn spikes are not built: only if Jithin asks at the beta.

## Where the first sound waits (early turns)

For turns spoken early (the first sentence is spoken while Claude still writes), the Speed table
also shows "Claude to first sentence" and "Voice for first sentence", both from the end of the
upload (migration 0033). Their sum is about `first_audio_ms`; `first_sound_ms` from the app adds
the network and playback. They tell which of the two to work on first; typed turns and old turns
have no value and are left out.

## How sign-in works

- The token goes in the login form, never in a URL, and is compared in constant time.
- A correct token sets a cookie that holds no token: a random session id, an expiry and a
  signature (key derived from `API_TOKEN` with a label, so changing the token signs everyone
  out). `HttpOnly`, `SameSite=Lax`, `Secure` unless the host is localhost, 12 hours, path
  `/admin`.
- The valid session ids are kept in memory. `Sign out` removes the id, so a copied cookie
  stops working at once. A server restart signs everyone out.
- After 20 failed logins in 10 minutes, from anywhere, wrong tries get 429 until the window
  passes; the right token still gets in, so wrong tries cannot lock the admin out. A wrong
  token also waits one second. Failures are logged without the token.
- Every `/admin` response carries `Cache-Control: no-store`, `X-Frame-Options: DENY`,
  `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and a Content Security
  Policy that allows no script, only inline styles. There is no JavaScript on the pages.
- The bearer token for the app's JSON routes does not open `/admin`, and the cookie does not
  open the JSON routes.

## What it shows

`?range=7` (default) or `?range=30`. Each section is its own query and fails alone with
"Could not load this section."

1. **Practice:** sessions, practice days and minutes, a bar per day.
2. **Speed:** p50 and p90 of speech to text, Claude, voice, time to first sound (when the app
   sends it, see PR 104) and the whole turn. A p90 over 6 s is marked "slow".
3. **Failed turns:** count, share, and the latest ones with stage and reason.
4. **Cost and tokens:** needs the four `CLAUDE_PRICE_*` settings for dollars; without them
   only tokens show. Amounts have three decimals because one session costs a few cents.
5. **Latest feedback:** rating, kind, text (escaped, cut at 600 characters), app, device and
   network.

Differences from the spec: no "Show" checkbox on the login field (the Content Security Policy
allows no script); the per-session table has no minutes column; the "Show more" links raise
the lists to 100 rows.

## The People page (`/admin/people`)

A view-only list of everyone with an account, and one page per person
(`/admin/people/<id>`). `?range=14` (default) or `30`; the list has two tabs, "Needs a look"
and "Everyone" (default, needs-a-look first), and `?sort=look|last|cost` on Everyone.

**Privacy rule.** The pages show only numbers, dates, chip words and mistake type names. They
never show what a person said or what Lily said: no transcript, example sentence, fix,
goal, job or interest. The one exception is the feedback text the person sent on purpose.
The store queries behind it select no such columns, and `tests/test_admin_people.py` and
`tests/test_people.py` search the output for seeded secret strings.

**Attention chips** (all settings are in `.env.example`):

- Quiet N days: no practice for `ATTENTION_QUIET_DAYS` (default 5); a new person counts from
  the day they joined.
- Failing N%: failed turns above `ATTENTION_FAILED_PERCENT` (default 10) with at least 5 turns.
- Near limit a/b: today's turns at `ATTENTION_LIMIT_PERCENT` (default 80) of the daily limit.
- No consent yet / Old consent: only while `REQUIRE_CONSENT` is on.
- A disabled person gets no chips.

## Not included

Editing people from the page (a later issue), alerts, charts libraries.
Hosting note: this is a single shared token for one maintainer. On a public server it is as
strong as `API_TOKEN` (use 32 random bytes).
