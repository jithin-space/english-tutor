# Project skills (third party)

Design skills for the team's UI/UX work. Copied unmodified except where noted. Read each SKILL.md before trusting it; none of these skills ships executable scripts (the Apple skill's checker scripts and Apple's HIG text were deliberately left out).

| Skill folder | Source | Licence | Notes |
|---|---|---|---|
| `apple-design/` | [dickwu/apple-design-skill](https://github.com/dickwu/apple-design-skill) `plugin/skills/apple-design` @ 244c446 | MIT, (c) 2026 Peilin Wu | The plugin variant. It omits Apple's Human Interface Guidelines pages (copyright Apple, not covered by MIT). Assets keep a `.md` suffix, so no CSS/HTML is shipped as code. |
| `animate`, `animation-vocabulary`, `break-ui`, `choreograph`, `emil-design-eng`, `find-animation-opportunities`, `gestures`, `improve-animations`, `interrupt-ui`, `learn-taste`, `prototype`, `remove-animations`, `review-animations` | [emilkowalski/skills](https://github.com/emilkowalski/skills) `skills/*` @ 8191efe | MIT, (c) 2026 Emil Kowalski | Web, React and Swift specific skills (ask-*, mobile-native, animate-expo, write-swift, fix-layout-shift, animation-performance, pick-ui-library, apple-design) were left out as irrelevant to Kotlin/Compose. |

Token note: only `apple-design` and `animate` are model-invocable (their descriptions load each session). The others set `disable-model-invocation: true`; call them by name, e.g. `/choreograph`.

Licence texts: `third-party-licenses/`. These skills target web and Apple platforms. For Compose, take their principles (motion purpose, springs, interruptibility, choreography), not their code.
