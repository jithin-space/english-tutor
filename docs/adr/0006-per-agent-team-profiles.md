# 0006. Per-agent team profiles in .claude/, extractable as a team kit

- Status: accepted (Jithin, 12 Dec 2026)
- Date: 2026-12-12

## Context

Jithin wants each AI team member (Vikram, Anjali, Kiran, Sam, Neha, Divya, Arjun) defined as a profile with its own skills, kept in `.claude/`, so the same setup can later become an organisation template outside this repo. Today the roles live only in the project instructions and in each thread's brief. PR 45 adds 14 design skills; 12 are `disable-model-invocation`.

What the current Claude Code docs say (checked 12 Dec 2026):

- Subagent file: `.claude/agents/<name>.md`, YAML frontmatter plus a Markdown body that becomes the system prompt. Only `name` and `description` are required. Useful fields: `tools`, `disallowedTools`, `model` (`sonnet`/`opus`/`haiku`/id/`inherit`), `skills` (preload, first 32), `memory`, `effort`, `maxTurns`, `isolation: worktree`, `permissionMode`, `hooks`, `mcpServers`.
- Skills: flat folders `.claude/skills/<name>/SKILL.md`. No per-agent folder scoping exists. A subagent can call any project skill through the Skill tool unless `Skill` is removed from its tools. The `skills:` field only preloads full text.
- `disable-model-invocation: true` skills can NOT be preloaded into a subagent, and Claude cannot invoke them itself. Only the user can, via `/name`.
- Plugins (`.claude-plugin/plugin.json`, `agents/`, `skills/`, `marketplace.json`) are the supported way to share a bundle. Plugin skills and agents are namespaced (`team-kit:neha`). Plugin agents ignore `hooks`, `mcpServers` and `permissionMode`, and have the lowest precedence, so a repo's own `.claude/agents/` file overrides them. Repos can list a marketplace in `.claude/settings.json` (`extraKnownMarketplaces`, `enabledPlugins`); contributors still run `claude plugin install ... --scope project` once, and the marketplace registers only after folder trust.
- Subagents may nest up to three levels by default; `claude --agent <name>` runs a definition as the main session (CLI only).
- Agent teams are experimental (`CLAUDE_CODE_EXPERIMENTAL_AGENT_TEAMS=1`), interactive sessions only, one team per session, no nested teams, no project-level team file (`.claude/teams/` is ignored), the definition's `skills` are not applied to teammates, and every teammate is a full context, so token cost is high.

## Options compared

| | A. Role charters + subagents (orchestrator-worker) | B. Agent teams | C. Skills only, roles in thread briefs (today) |
|---|---|---|---|
| Role defined in | `.claude/agents/*.md` | same files, spawned as teammates | prose in project instructions |
| Enforced tools/model | yes, when run as subagent or `--agent` | tools/model yes, skills no | no |
| Tokens | low to medium | high | lowest |
| Fits our cloud threads | partly (see below) | no, interactive only and experimental | yes |
| Reuse elsewhere | easy, files plus plugin | files only, runtime state is local | hard |

Community write-ups (e.g. Addy Osmani's orchestration patterns) agree on the same shape: one persona per task is the cheapest default, parallel fan-out only for independent work, human or main agent as the single orchestrator, and avoid router personas, personas that call personas, and deep coordinator trees.

## Decision: A, with files as the single source of truth

1. **One file per member**: `.claude/agents/{vikram,anjali,kiran,sam,neha,divya,arjun}.md`. Each holds: `description` (when to use), `model`, least-privilege `tools`, then a body with role, responsibilities, what they never do (for example Neha never edits code), hand-offs (who they report to, what they hand over), status-page duty, and a **skill map**.
2. **Models**: Sonnet by default (Jithin's token budget). Opus only for Kiran, Sam and Neha (coding and review). Vikram, Anjali, Divya, Arjun on Sonnet. Effort stays default.
3. **Tools** (examples): Neha `Read, Grep, Glob, Bash, WebFetch` and no Edit/Write; Kiran and Sam also get the web tools; Anjali `Read, Grep, Glob, Bash` (for `gh`); Divya and Arjun add `WebSearch, WebFetch, Write` for research and design notes; Kiran and Sam get edit tools.
4. **Skills stay flat** in `.claude/skills/` (the platform has no per-role folders). Role ownership is a *map* in each agent's frontmatter (`skill_map`, checked by CI), plus one table in `.claude/team/README.md`. The 12 disabled design skills stay disabled, to keep every session's context small; the agent reads the file with `Read` when it needs one. Only 1 or 2 small, always-needed skills per role go into `skills:` preload, and those must not be disabled.
5. **How a thread adopts a role**: the thread brief starts with "You are Kiran. Read `.claude/agents/kiran.md` first and follow it." Cloud project threads are ordinary sessions, so as far as I can tell the file's `tools` and `model` are not enforced there. The model is set per thread by Vikram; tool limits are advisory in the charter. They are enforced in the CLI (`claude --agent neha`) and when Vikram runs a role as a subagent.
6. **Subagent use is deliberate, not default**: a one-level fan-out for focused jobs only, for example Neha as a fresh-context reviewer, or Divya researching while Kiran codes. No router persona, no persona-to-persona chains, no agent teams for now.
7. **Reusable vs project-specific**: agent files contain no repo facts. Project facts (stack, commands, flow, status page) live in `CLAUDE.md` and `.claude/team/PROJECT.md`. Stack roles are written as templates (`mobile-dev`, `backend-dev`) with the English Tutor names as the filled-in instance.

## Team change process (Vikram manages it while the project runs)

Everything is a file in the repo, so every change is a small PR, reviewed by Neha, with a line in the changelog.

| Change | Who proposes | Steps | Approval |
|---|---|---|---|
| Edit or add a skill | Any member asks Vikram, or Vikram sees a gap | Edit or add `.claude/skills/<name>/SKILL.md`; set `disable-model-invocation` unless the skill is small and always needed; update the skill map in the owning agent files and in `.claude/team/README.md` | Neha reviews the PR, CI skill-map check green, auto-merge. Jithin only if it adds a licence or a large skill |
| Assign or move a skill between agents | Vikram | Edit the skill map in the agent files (and `skills:` preload if used), update README table | Neha |
| Change an agent's model or tools | Vikram, when Jithin asks or cost changes | Edit frontmatter in `.claude/agents/<name>.md` | Neha; Jithin for any move to Opus (token cost) |
| Add a new agent | Vikram, after a gap shows up (or Jithin asks) | 1. New `.claude/agents/<name>.md` from `.claude/team/agent-template.md`. 2. Add the role to the project instructions. 3. Create a status card `members/<id>` in the status database. 4. Add a README row and changelog line. 5. Brief the first thread with "Read your agent file first". | **Jithin approves every new role** (product and cost decision); Neha reviews the PR |
| Retire an agent | Vikram | Move its file to `.claude/agents/_retired/` (not loaded), remove the status card, changelog line | Jithin |

Rules: one concern per PR; skills are improved from real use (a member who hits a gap or a wrong instruction tells Vikram in their handoff, and Vikram batches those into a weekly "team tune-up" PR instead of many small ones, to save tokens); no change takes effect in a running thread until its next brief, because the file is read at the start. `.claude/team/README.md` keeps the roles table, the skill map and a **Changelog** (date, change, PR, reason), newest first. When the kit is extracted later, the same process applies in the kit repo and projects bump the kit version.

## Extraction later (not built now)

- Phase 0 (this ADR): everything in `.claude/` in this repo.
- Phase 1, when a second project needs it: move agents, shared skills and `team/README.md` into a `team-kit/` folder as a plugin (`plugin.json`, `agents/`, `skills/`), add a `marketplace.json`, and put it in its own repo, for example `jithin-space/team-kit` (same AGPL-3.0 as this repo unless Jithin decides otherwise). Because identity comes from `name` and files hold no repo facts, this is a `git mv` plus two JSON files.
- Consumers add `extraKnownMarketplaces` and `enabledPlugins` to their `.claude/settings.json`, then `claude plugin install team-kit@<marketplace> --scope project`. A project overrides any role by dropping a same-named file in its own `.claude/agents/`. For a whole organisation, managed settings can force-install it.
- A version tag on the kit repo pins what each project uses.

## What the platform cannot do today

- No per-agent skill folders or per-agent hiding of skills. Preload works only for non-disabled skills.
- No project-level agent-team definition. Teams are runtime-only, interactive, experimental.
- Cloud project threads cannot select an agent definition at start, so tool and model limits are not enforced there (unverified; I could not test it from inside a thread).
- Plugin agents drop `hooks`, `mcpServers`, `permissionMode`; anything needing those must be copied into the repo.
- The live status page, project chat, project memory and Jithin's usage limits belong to the Claude project, not the repo, so they do not travel with the kit. The kit documents the status protocol only.
- A repo setting cannot force-install a plugin by itself; each contributor runs one install command.

## Consequences

Easier: one place to read and change a role, role-specific tool and model limits where enforced, clean path to a reusable kit. Harder: the skill map can drift from `.claude/skills/`; a small CI check (every skill named in an agent file exists) will cover that. Revisit when agent teams leave experimental status or cloud threads can start from an agent file.

## Implementation (issue #47)

7 agent files, `.claude/team/README.md` (roles, flow, skill map, change process, changelog), `.claude/team/PROJECT.md`, `.claude/team/agent-template.md`, `scripts/check_team.py` run by CI, and a link from `CLAUDE.md`. Skill maps live in each agent's frontmatter (`skill_map`, ignored by Claude Code, read by the check). Arjun's design skills sit under `skill_map_pending` until PR 45 merges.
