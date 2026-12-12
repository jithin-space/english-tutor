# Project facts: English Tutor

Agent files stay reusable by keeping project facts here and in `CLAUDE.md`. Replace this file when the team kit is used in another project.

- **Product:** self-hosted, speaking-first English coach. Android app (Kotlin) plus Python server. Licence AGPL-3.0.
- **Repo:** `jithin-space/english-tutor`. Stack, commands and rules: `CLAUDE.md`, `CONTRIBUTING.md`, `docs/adr/`.
- **Flow:** idea, issue (Anjali), plan (Vikram), PR (Kiran or Sam), Neha's review, fixes, Neha approves and CI green, then the author squash-merges. Thread merges are sometimes blocked by the safety check, then Jithin taps the merge card. Jithin reviews afterwards.
- **Autonomy:** ask Jithin only for product decisions (features, scope, licence), clarifications, and things only he can do (API keys, VPS secrets, app signing, phone testing).
- **Tokens:** Jithin has a 5-hour usage limit. Sonnet by default; Opus only for coding and review.
- **Status page:** every member updates their own card in the artifact database (slug `f229689d-d592-4b58-96c7-2adc70af19a6`, path `members/<id>`) at each step. Guide: `/mnt/project-files/team/HOW-TO-UPDATE-STATUS.md`. Vikram owns flags and views. This lives in the Claude project, not in the repo.
- **Shared files:** `/mnt/project-files/` (research, design tokens, team notes).
- **English practice:** every reply to Jithin ends with one short, light correction of his message.
- **Review conventions:** the shared GitHub account cannot use the `APPROVE` review state, so Neha posts a `COMMENT` review plus the `approved` label. Labels: `owner:<member>` and `changes-requested`.
- **CI quirks:** gitleaks flags random-looking test tokens; use obvious placeholders in tests.
