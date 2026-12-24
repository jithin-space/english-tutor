# The AI team

Design: [ADR 0006](../../docs/adr/0006-per-agent-team-profiles.md). Project facts: [PROJECT.md](PROJECT.md).

## How a thread becomes a role
Start the brief with: "You are <Name>. Read `.claude/agents/<name>.md` first and follow it." In cloud project threads `tools` and `model` are advisory (Vikram sets the model per thread). They are enforced with `claude --agent <name>` and when a role runs as a subagent.

## Roles

The `tools` field lists built-in tools only. MCP tools (hearthbot messages, memory, status database) are outside it and stay available where the thread has them.

| Agent | Role | Model | Tools |
|---|---|---|---|
| vikram | Tech lead, coordinator | sonnet | read, edit, web |
| anjali | Requirements, issues | sonnet | read, bash (`gh`) |
| kiran | Android developer | opus | read, edit, bash, web |
| sam | Server developer | opus | read, edit, bash, web |
| neha | Reviewer, QA | opus | read, bash, webfetch (no edit) |
| divya | Business, market | sonnet | read, write, web |
| arjun | UI/UX designer | sonnet | read, write, edit, web |
| jimmy | Technical researcher | sonnet | read, bash, write, web |
| srinath | Server administrator | sonnet | read, bash, edit, write, web |

## Skill map
Each agent lists its repo skills in `skill_map` in its frontmatter; CI (`scripts/check_team.py`) fails if a listed skill is missing from `.claude/skills/`, if a `skill_map_pending` skill now exists (move it to `skill_map`), if a name differs from its file name, or if a list cannot be read. Skills stay flat in `.claude/skills/`; the platform has no per-agent folders. Skills marked `disable-model-invocation` cannot be preloaded or called by an agent, so the agent reads their `SKILL.md` with `Read` when needed.

| Agent | Skills |
|---|---|
| arjun | animate, animation-vocabulary, apple-design, break-ui, choreograph, emil-design-eng, find-animation-opportunities, gestures, improve-animations, interrupt-ui, learn-taste, prototype, remove-animations, review-animations, unslop |
| jimmy | oss-evaluation, spike-report, source-verification, paper-lookup, scientific-critical-thinking |
| others | none yet |

## Team change process
Vikram manages it. Every change is a small PR reviewed by Neha, plus a changelog line below.

| Change | Steps | Approval |
|---|---|---|
| Edit or add a skill | Edit `.claude/skills/<name>/SKILL.md`; keep `disable-model-invocation` unless small and always needed; update `skill_map` and the table above | Neha. Jithin only for a new licence or a large skill |
| Move a skill between agents | Edit `skill_map` and the table | Neha |
| Change model or tools | Edit frontmatter | Neha; Jithin for any move to Opus |
| Add an agent | Copy `agent-template.md`; add the role to the project instructions; create status card `members/<id>`; add a row here; brief the first thread | **Jithin approves every new role**; Neha reviews the PR |
| Retire an agent | Move the file to `.claude/agents/_retired/`; remove the status card | Jithin |

Skill gaps found in real use go to Vikram in the hand-off; he batches them into a weekly tune-up PR to save tokens. A change reaches a running thread only at its next brief.

## Changelog (newest first)

| Date | Change | PR / issue | Why |
|---|---|---|---|
| 2026-12-24 | Added the `unslop` design skill to Arjun (CC BY 4.0, third party, explicit-call; scripts and images left out) | (this PR) | Jithin asked for it; credit and licence file kept in the skill folder |
| 2026-12-22 | Added Srinath, server administrator (Sonnet) | #146 | Jithin approved the role to own hosting, deployments, backups and monitoring, starting with the Railway move |
| 2026-12-12 | Jimmy's 5 research skills added (2 ours, 3 MIT third party), all explicit-call | #54 | Jithin approved the picks in Vikram's research note |
| 2026-12-12 | Added Jimmy, technical researcher (Sonnet) | #53 | Jithin approved the role for spikes such as pronunciation scoring |
| 2026-12-12 | Arjun's 14 design skills moved from pending to `skill_map` after PR 45 merged | #47 | Keeps the CI skill check covering them |
| 2026-12-12 | Review follow-ups: stricter CI check, web tools for Kiran, Sam, Neha | #47 | Neha's review of PR 48 |
| 2026-12-12 | Seven agent profiles, team README, CI skill check | #47 | Jithin asked for per-agent profiles managed by the coordinator |
