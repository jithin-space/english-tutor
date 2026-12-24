# Project skills

Third-party design skills for UI/UX work (Arjun), research skills for Jimmy, and our own `oss-evaluation` and `spike-report`. Copied unmodified except where noted. Read each SKILL.md before trusting it; only `paper-lookup` ships Python scripts (stdlib only, network calls only when run, writes only the `--output` file you name). Read them before running. The Apple skill's checker scripts and Apple's HIG text were deliberately left out.

| Skill folder | Source | Licence | Notes |
|---|---|---|---|
| `apple-design/` | [dickwu/apple-design-skill](https://github.com/dickwu/apple-design-skill) `plugin/skills/apple-design` @ 244c446 | MIT, (c) 2026 Peilin Wu | The plugin variant. It omits Apple's Human Interface Guidelines pages (copyright Apple, not covered by MIT). Assets keep a `.md` suffix, so no CSS/HTML is shipped as code. |
| `animate`, `animation-vocabulary`, `break-ui`, `choreograph`, `emil-design-eng`, `find-animation-opportunities`, `gestures`, `improve-animations`, `interrupt-ui`, `learn-taste`, `prototype`, `remove-animations`, `review-animations` | [emilkowalski/skills](https://github.com/emilkowalski/skills) `skills/*` @ 8191efe | MIT, (c) 2026 Emil Kowalski | Web, React and Swift specific skills (ask-*, mobile-native, animate-expo, write-swift, fix-layout-shift, animation-performance, pick-ui-library, apple-design) were left out as irrelevant to Kotlin/Compose. |
| `paper-lookup`, `scientific-critical-thinking` | [K-Dense-AI/claude-scientific-skills](https://github.com/K-Dense-AI/claude-scientific-skills) `skills/*` @ 06ce43d | MIT, (c) 2025 K-Dense Inc. | Copied unmodified except `disable-model-invocation: true` added. `paper-lookup` ships stdlib scripts that call scholarly APIs only when run. `scientific-critical-thinking` mentions an optional `scientific-schematics` skill that we do not ship. `literature-review` was left out: it needs `requests`, optional `parallel-cli`, Pandoc and an OpenRouter key. |
| `unslop/` | [heydamir/unslop](https://github.com/heydamir/unslop) @ 7b01aa9 | CC BY 4.0, (c) Damir Sokolovsky | Scripts and sample images left out; Lilibo section and `disable-model-invocation` added. The licence text is in `unslop/LICENSE`, not in `third-party-licenses/`. Credit must stay in every copy. |
| `source-verification` | ours | AGPL-3.0 (this repo) | A checklist only. The two scripts first proposed from 199-biotechnologies/claude-deep-research-skill were dropped: that repo has no LICENSE file, only a README line. |
| `oss-evaluation`, `spike-report` | ours | AGPL-3.0 (this repo) | Written for Jimmy's spikes. |

Token note: only `apple-design` and `animate` are model-invocable (their descriptions load each session). The others set `disable-model-invocation: true`; call them by name, e.g. `/choreograph`.

Licence texts: `third-party-licenses/`. These skills target web and Apple platforms. For Compose, take their principles (motion purpose, springs, interruptibility, choreography), not their code.
