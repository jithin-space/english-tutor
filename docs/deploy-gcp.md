# Deploying on Google Cloud (Mumbai), free trial, personal use

Jithin chose this on 22 Dec 2026 for his own practice while the free trial lasts. It is **not**
the beta host (the trial ends after 90 days); see "When the trial ends". Everything here is a
plain Docker Compose server, so the same steps move to any other VPS (`deploy.md`, "Run on a VPS").

Screens and prices change. The click paths are from Google's pages of Oct to Dec 2026 and must be
checked on screen; correct this page after the first run. Nothing here is tested on Google yet.

## What the trial gives and costs

From [Google's trial FAQ](https://cloud.google.com/signup-faqs?hl=en): **$300 of credit, valid 90
days**. A card is asked for to verify identity. You are **not charged** unless you press "Upgrade"
yourself. When the credit is spent or 90 days pass, servers stop; you can still recover them for 30
days by upgrading, after which they are deleted.

Estimated cost per month, Mumbai (`asia-south1`):

| Item | Price | Source |
|---|---|---|
| `t2d-standard-4` (4 vCPU, 16 GB, AMD) | about $81.42 | third-party price tracker (hourly x 730); Google's own page showed no regional table; check the console price before saving |
| `e2-standard-4` (4 vCPU, 16 GB) | $117.51 | same tracker. **Too slow for the voice, see below** |
| 50 GB balanced disk | about $5 (balanced is $0.10 per GB-month) | [Google disk prices](https://cloud.google.com/compute/disks-image-pricing) |
| External IPv4 address | about $3.65 ($0.005 per hour) | [Google network prices](https://cloud.google.com/vpc/network-pricing) |
| Traffic out (reply audio) | under $1 (first 1 GiB free, then $0.12 per GiB; incoming is free) | same |

**Use `t2d-standard-4`, not E2.** Seen on 22 Dec 2026 on Jithin's server (one afternoon, not a rule for every account) with one fixed sentence sent to
Kokoro (the text-to-speech service): on `e2-standard-4` (Intel Xeon 2.2 GHz, 2 cores with 2 threads each, CPU steal
0 to 2 percent) it took 4.7 to 5.1 s for 5.35 s of audio (four runs, ratio 0.88 to 0.96, so replies lag and sentences gap); on
`t2d-standard-4` (AMD EPYC 7B13, 4 cores, 1 thread each) it took 1.6 to 1.8 s (four runs, ratio 0.29 to 0.34). E2 is also dearer.
Text-to-speech was the slow stage (7.5 s median on E2), so the cores, not the Whisper or Claude settings, were
the problem.

With disk and address (about $8.65) the server costs about **$90 a month (about 8,000 INR at 88.5 INR per dollar)** and the $300 credit lasts
about 100 days, longer than the 90-day trial. So keep 4 vCPU and do **not** shrink the server: fewer cores would
slow the voice, and the v0.2 pronunciation scorer needs about 2.5 GB more memory (issue #74, at least 8 GB). Stopping
the server when it is not needed stops the compute charge (the disk still bills).

To time any machine type the same way, run this on the server in `~/english-tutor/server` (it changes nothing and
needs no secrets; read runs 2 to 4, the first is a cold start). A ratio under about 0.7 is fine; above 1 the voice has gaps:

```
docker compose exec -T api python - <<'PY'
import time, httpx
t = "That is a good start. Tell me about your week, and I will help with the words you are not sure of."
c = httpx.Client(base_url="http://kokoro:8880", timeout=60)
for i in range(4):
    s = time.monotonic()
    r = c.post("/v1/audio/speech", json={"model": "kokoro", "input": t, "voice": "af_heart", "speed": 0.95, "response_format": "wav"})
    e = time.monotonic() - s
    secs = (len(r.content) - 44) / 48000
    print(f"run {i}: {e:.2f} s to make {secs:.2f} s of audio, ratio {e/secs:.2f}")
PY
```

## Order of steps (who does what)

**Jithin does these, in order (about 45 minutes):**
1. Create the Google Cloud trial account (step 1).
2. Set the budget alert (step 2).
3. Create the server (step 3) and log in with the browser SSH button.
4. Sign in to Tailscale on the server and enable HTTPS, no Funnel (step 5).
5. Type the secrets into `.env` on the server himself (step 6).
6. Add calendar reminders for day 60 and day 80 (step 10).
7. Say "go" when the tests have passed and he wants the laptop data moved (step 9).

Srinath writes the commands and reads the numbers Jithin pastes. Srinath never sees `API_TOKEN`,
`ANTHROPIC_API_KEY` or `BACKUP_KEY`. Jimmy runs the load test with a non-owner test invite.

## 1. Sign up for the trial (Jithin)

1. Open <https://cloud.google.com/free>, sign in with a Google account, click **Get started for free**.
2. Choose country India, accept, enter name, address and a card. A small pending authorization may
   show for a few days; it is not a charge.
3. **Paying from India with UPI:** Google's [UPI page](https://docs.cloud.google.com/billing/docs/resources/upi-payment-india)
   says a prepayment (typically 500 to 1000 INR) is needed before UPI can be used, and automatic
   payments use a UPI mandate. Google's docs do **not** say whether this keeps the account on the free
   trial, and do not state the mandate's maximum amount. Prefer a card if you have one. If the
   sign-up shows a UPI payment or a large "paid successfully" amount, **stop
   and do not create a server** until you have checked:
   - Console, **Billing**, **Overview**: the account must say **Free Trial account** (not "Paid account")
     and show the $300 free credit with an **Activate** button. See [free trial docs](https://docs.cloud.google.com/free/docs/free-cloud-features).
   - Your bank app: was money debited, or is it only a mandate limit (a maximum Google may charge later)?
   - Billing, **Transactions** and **How you pay**: look for any payment or balance.
   If it is a paid account or money was taken (refund rules from Google's [billing issues page](https://docs.cloud.google.com/billing/docs/how-to/resolve-issues), checked 22 Dec 2026): Billing, **How you pay**, **Request a refund** (only a
   Billing Administrator sees it, only when unused funds exist; refunds return to the original payment
   method). Authorization holds and unused promotional credit are not refunded, and holds are released
   by themselves. Write to Cloud Billing Support (free) from the Billing page for anything else.
   To stop the mandate: in Google Pay (or your UPI app), profile picture, **Autopay**, **Live** tab, tap
   the Google Cloud mandate, **Cancel autopay**, enter the UPI PIN
   ([Google Pay help](https://support.google.com/pay/india/answer/10840624?hl=en-IN)).
   Never paste bank or UPI details into GitHub or the thread; describe amounts only.
4. Do **not** click **Upgrade** anywhere. Use a personal Google account, not the startup's, until
   the startup's use is decided.

## 2. Budget alert (Jithin)

1. Console menu, **Billing**, **Budgets & alerts**, **Create budget**. Name `tutor-trial`.
2. Scope: all services. Amount: **₹11,500** per month (about $130; the billing account shows rupees,
   so enter rupees. If your account shows dollars, enter $130). Alert thresholds: 50%, 90%, 100% of
   actual spend, email to billing admins (Jithin).
3. **Exclude the credits.** In the budget's **Savings** section, untick **every** box (including **Free
   tier credits** and **Promotional credits**, also labelled "Promotions"). All are ticked by default, and then the $300 trial credit
   would hide the spend and the alerts would never fire
   ([Google's budget docs](https://docs.cloud.google.com/billing/docs/how-to/budgets)). With them
   unticked, the budget counts the full cost before credits, so the alerts show how fast the $300
   is being used, which is what we want. A budget only warns; it does not stop spending. The trial
   stopping at $300 is the real limit, because no upgrade means no billing. Emails go to the billing
   admin (Jithin) only; he pastes the amounts into the thread for Srinath to read.

## 3. Create the server (Jithin)

1. Console, **Compute Engine**, **VM instances**, enable the API when asked, **Create instance**.
2. Name it as you like; this is the **instance name** that the `gcloud` commands below call `<instance-name>`. The guide uses `tutor-gcp` only for the Tailscale name. Region **asia-south1 (Mumbai)**, any zone.
3. Machine: General purpose, **T2D** (AMD), `t2d-standard-4`. If the console does not offer T2D for your
   zone, pick another zone in asia-south1; if it still fails, a quota message is the cause (trial accounts may not be able to raise
   quotas) and `c2d-standard-4` is a possible next choice, **not measured and not price-checked** (look at the console price; C2D may need its own quota): run the timing below first, target a ratio well under 0.5, before putting data on it. Avoid E2 (too slow, see above). Check the price shown on the right
   (about $0.11 an hour) before pressing Create. After creating, check the Management section: **Automatic restart**
   on and **On host maintenance** (T2D may offer only Terminate; then the server restarts after Google maintenance).
4. Boot disk: click **Change**: Debian 12 or 13, **Balanced persistent disk**, size **50 GB**.
   **Trap seen on 22 Dec:** the form keeps the default size of **10 GB** unless you change it here, and the
   first Docker build can then run out of space.
5. Firewall (checkboxes): leave HTTP and HTTPS **off**. The phone reaches the server through
   Tailscale, so no web port is opened to the internet. Note that the default network still opens
   port 22 (SSH) to the whole internet; step 5 closes that once Tailscale SSH works.
6. **Identity and API access:** choose **No service account**. The default one has Editor rights on
   the whole Google project and any container could use it through the metadata server; the tutor
   needs none. Under Management, check that **Automatic restart** is on and **On host maintenance**
   is **Migrate VM instance** if the console offers it (E2 does; T2D may offer only **Terminate**, see step 3). With
   Terminate plus Automatic restart the server restarts after maintenance and Docker brings the app back
   (`restart: unless-stopped`). Both settings are still to be checked on Jithin's `t2d-standard-4` server.
   Under Metadata, add `enable-oslogin` = `TRUE`. **Trap seen on 22 Dec:** the service account is
   pre-set to the Compute Engine default and is easy to leave. After creating, open the server's page,
   **Security and access**, and check it says no service account. If not: stop the server, **Edit**, change it,
   save, start. Also untick **Install Ops Agent** if the form offers it (nothing can be sent without a service
   account, so as far as I know it only uses memory), and note the form attaches a snapshot schedule `default-schedule-1`
   (step 8).
7. Create. Click **SSH** in the list for a browser terminal (no key setup).
8. Optional: in the instance's Observability, enable the default alert for CPU if offered.

## 4. Prepare the server (Jithin pastes, Srinath wrote)

```sh
sudo apt-get update && sudo apt-get install -y git sqlite3 jq
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker "$USER"          # then close and reopen the SSH window
sudo systemctl enable --now docker
git clone https://github.com/jithin-space/english-tutor.git
cd english-tutor/server && cp .env.example .env && chmod 600 .env
```

The only open port is SSH. Docker publishes the API on `127.0.0.1:8000` only; keep it that way
(see the Docker and ufw note in `deploy.md`). Do not use `--profile https`: Caddy is not needed
because Tailscale gives the HTTPS address.

## 5. HTTPS for the phone, and SSH from the laptop, with Tailscale (Jithin)

Do this before the settings, so the address exists. Same as `deploy.md`, "Option A", on the server:
`curl -fsSL https://tailscale.com/install.sh | sh`,
`sudo tailscale up --ssh --operator=$USER --hostname=tutor-gcp` (`--ssh` lets the laptop log in over
the tailnet, which the backups in step 8 need), open the printed link on any device to
sign in with the account the phone uses, then `tailscale serve --bg 8000`. When it prints the
link to enable Serve, **untick Funnel** and enable HTTPS, and run the command again. Check:
`tailscale funnel status` must not say "Funnel on". The address is `https://tutor-gcp.<tailnet>.ts.net`.
The phone needs the Tailscale app signed in to the same account. Remember the laptop's
NetBird note in `deploy.md` applies to the phone, not to this server.

Then test from the laptop: `ssh <your-VM-user>@tutor-gcp` (find the user name with `whoami` on the
server; Tailscale may ask you to confirm in the browser).

**Closing port 22 (only if Tailscale SSH works):**
1. From the laptop, `ssh <your-VM-user>@tutor-gcp` logs in, and `sudo reboot` followed by a new login
   after a minute also works (Tailscale must come back by itself after a restart).
2. Console, **VPC network**, **Firewall**, open `default-allow-ssh` and delete it. The browser SSH button
   stops working.
3. **To get back in** if Tailscale is ever down: Firewall, **Create firewall rule**, name `allow-ssh-temp`,
   direction ingress, action allow, targets all instances, **source IPv4 range `<your-IP>/32`**
   (search "what is my IP"), protocols **tcp:22**, create. Use `0.0.0.0/0` only briefly if the browser
   SSH button will not connect from your IP, and delete the rule again afterwards.

**If Tailscale SSH does not work, do not delete the rule.** The fallback
`gcloud compute ssh <instance-name> --zone <zone>` and `gcloud compute scp` also need tcp:22. Install the
`gcloud` CLI on the laptop (<https://cloud.google.com/sdk/docs/install>), run `gcloud auth login`, and
instead restrict `default-allow-ssh` to `<your-IP>/32` (edit the rule, change the source range).
The address works only once the app runs (step 6); `tailscale serve` can be set up first.

## 6. Settings and secrets (Jithin types them on the server)

Now `cd ~/english-tutor/server` and edit with `nano .env`. Never paste these into chat. Values and reasons are in
`deploy-railway.md` ("Variables"); the ones that differ here:

| Variable | Value |
|---|---|
| `API_TOKEN` | new: `openssl rand -hex 32`. It replaces the laptop's owner token; enter it in the app |
| `ANTHROPIC_API_KEY` | your key (Jithin only) |
| `CLAUDE_MODEL` and the four `CLAUDE_PRICE_*` | `claude-sonnet-5-5` and `2.00`, `0.10`, `2.50`, `10.00` (not the `.env.example` default) |
| `BACKUP_KEY` | made as described below; **save a copy in a password manager** |
| `PUBLIC_URL` | the `https://…ts.net` address from step 5 (invite links and QR codes use it) |
| `ADMIN_ENABLED` | `false` for now |
| `API_DOMAIN`, `API_BIND` | leave empty and default |

Make the backup key after the first start (it needs the built image), then restart:
`docker compose up -d --build`, `docker compose run --rm api python -m app.backup keygen`, put the
printed key in `.env` as `BACKUP_KEY`, then `docker compose up -d` again. Check `docker compose ps`
(api and kokoro running). The first spoken turn is slow while Whisper downloads.

Finally, on the phone, open the app's Settings and enter the `https://tutor-gcp…ts.net` address and
the `API_TOKEN` (read it once on your own screen with `grep ^API_TOKEN ~/english-tutor/server/.env`).

## 7. Check it and compare with the laptop (Jithin runs, Srinath reads)

1. Without leaving the token in shell history:
   `read -rs API_TOKEN && export API_TOKEN` (type the token, Enter), then
   `cd ~/english-tutor/server && scripts/smoke.sh https://tutor-gcp.<tailnet>.ts.net`
   (and the spoken form with a WAV). `smoke.sh` does not print the token, so the output is safe to
   paste to the thread. Use the same `read -rs` form anywhere else the token is typed.
2. Practise 5 real turns on the phone on GCP, then 5 on the laptop at the same time of day.
3. Compare `GET /metrics/performance` medians and 95th percentiles. Targets: median first sound
   under 4 s, p95 under 8 s. Note the phone's network: Tailscale may relay and add delay.
4. `docker stats --no-stream` during a turn: write down api and kokoro memory.

**Load test (issue 115):** `server/scripts/load_check.py` runs one short talk alone, then three talks
at once with about ten spoken answers each (the server's own voice, as WAV), and prints the
median and slowest time to the learner's words, to the first sound and for the whole turn,
plus the errors by code. It stops at 36 paid Claude calls (about $0.25 to $0.35) and never prints
a token, a code, a transcript or a reply. It spends real money, so it needs the owner's own yes
in the server thread first, and it runs only while nobody else is in a talk. From
`~/english-tutor/server`:

```sh
docker compose exec -T api python -m app.admin invite "load test"        # prints a code
docker compose exec -T -e LOAD_INVITE_CODE=<the code> api python - < scripts/load_check.py
docker compose exec api python -m app.admin disable <id of "load test">  # when done
```

Notes: the invite code is on the command line (single use; delete the history line afterwards).
The script accepts the notice with version 3; if the server still asks for another version, set
`-e LOAD_CONSENT_VERSION=<that number>`. A test person can hit the daily session cap
(`USER_DAILY_SESSION_LIMIT`, 50), which the errors line would show.

Compare the three-at-once medians with the baseline. A median first sound that grows a lot, or any
error, means the server needs more room before more people join. Settings (talks, turns, the
paid-call limit, the pause between answers) are in the script's header.

## 8. Backups kept off the server, and the scratch restore test (before any real data moves)

1. Nightly encrypted backups run on the server once `BACKUP_KEY` is set (`deploy.md`, "Nightly
   encrypted backups"). They sit on the same disk, so also copy them away. Weekly, on the laptop:
   ```sh
   ssh <vm-user>@tutor-gcp 'cd ~/english-tutor/server && rm -rf ~/out && docker compose cp api:/app/data/backups ~/out'
   rsync -av <vm-user>@tutor-gcp:out/ ~/tutor-backups/
   ```
   (Tailscale SSH, or `gcloud compute scp --recurse <instance-name>:out ~/tutor-backups --zone <zone>`.) Keep the laptop copy after the trial ends.
2. Second layer inside Google: the form already attached a snapshot schedule, `default-schedule-1`
   (Compute Engine, **Snapshots**, **Snapshot schedules**). Do not add a second one. Open it and check
   that it is daily and keeps **7 days or less** (change it if not), region asia-south1; storage is billed per GB
   used, about $0.05 per GB-month, and only changed blocks are stored, so expect well under $1 a month (an estimate). A
   snapshot holds the whole disk: the learner database in plain form, `.env` with the keys, and the backups.
   So it counts as a copy of the data for the consent text (keep time = the schedule's days) and it
   disappears only when its retention ends. When you leave Google, delete the schedule and all snapshots.
   This disappears with the trial anyway.
3. **Scratch restore test:** make one test turn, run `docker compose exec api python -m app.backup run`,
   then run the full restore from `deploy.md` ("Restore (tested)": stop api, restore into a new
   file, swap, start, `python -m app.admin list`) with that backup. Check the test session is back.
   Then restore once from the copy that came back from the laptop. Write down what differed and
   correct this page. Nothing from the laptop moves before this passes.

## 9. Moving the laptop data (Jithin's go-ahead first)

Only after steps 7 and 8, and Jithin's "go". On the laptop, stop the server, copy the database with
SQLite's online backup (`deploy-railway.md`, "Migrating the laptop's data"), send `copy.db` to the
VM with `scp copy.db <vm-user>@tutor-gcp:~/` (or `gcloud compute scp copy.db <instance-name>:~/ --zone <zone>`), then on the VM:

```sh
cd ~/english-tutor/server && docker compose stop api
docker run --rm -v english-tutor_tutor-data:/data -v "$HOME":/in alpine sh -c \
  'cd /data && mv tutor.db tutor.db.broken; rm -f tutor.db-wal tutor.db-shm; cp /in/copy.db tutor.db && chown 1000:1000 tutor.db'
docker compose start api && docker compose exec api python -m app.admin list
```

When `list` shows the people, delete the plain-text copies of the learner's data: on the VM
`rm ~/copy.db` and `docker run --rm -v english-tutor_tutor-data:/data alpine rm /data/tutor.db.broken`,
and on the laptop delete the `copy.db` you sent. Keep only the encrypted backups.

Then enter the new address and token in the app. The laptop's own `tutor.db` is never changed, so
until the first real session on GCP, going back costs nothing; afterwards it loses those sessions.
Keep the laptop stack stopped, not deleted, for two weeks.

## 10. Reminder and leaving Google (Jithin)

- **Reminders:** add a calendar event on **day 80** after sign-up (10 days before the trial ends):
  "Trial ends in 10 days: back up and move the tutor". Also one for day 60.
- **Before the end:** run a backup, copy `~/tutor-backups` to the laptop, then choose: (a) the
  beta host (a ₹1,099 VPS, see the hosting comparison, or Railway) following `deploy.md`, "Run on a
  VPS"; restore the newest backup there with the same restore steps; install Tailscale or Caddy;
  enter the new address in the app. (b) Upgrade the Google account on purpose, only if the cost is
  accepted.
- **If you paid with UPI:** when you leave Google Cloud, or the trial ends and you do not upgrade,
  cancel the UPI mandate yourself (Google Pay, profile picture, **Autopay**, **Live**, the Google Cloud
  mandate, **Cancel autopay**) and check Billing, **Transactions** for any last charge. Add it to
  the day-80 reminder: "cancel the Google Cloud UPI mandate".
- **If you do nothing:** servers stop at the end, you can recover for 30 days by upgrading, then they
  are deleted and nothing is billed. Delete the budget, snapshots and VM yourself once data is safe.
