# English Tutor: design token sheet v3 (Arjun, 12 Dec 2026)
Replaces v2. Jithin chose: graphite + terracotta, Schibsted Grotesk (option C, 12 Dec). Mockups (bottom rows, "Home v4" and "All screens"): https://claude.ai/artifact/DFMnMGxqHB1DLJzo1T6FZe . Map into `ui/theme` (Color.kt, Type.kt, Shape.kt, Motion.kt). Dynamic colour OFF. Follow system light/dark.

## Colour (light / dark)
| Role | Light | Dark | Use |
|---|---|---|---|
| background | #F7F5F3 | #141416 | screen |
| surface (fields) | #EFEBE7 | #1D1D21 | inputs |
| outline / divider | #DAD4CD | #2C2C31 | dividers, field borders |
| onSurface | #211F1C | #EDEBE8 | text |
| onSurfaceVariant | #67615B | #AAA6A2 | secondary text |
| primary (terracotta) | #AE5129 | #F0A27A | the main action and eyebrows only |
| onPrimary | #FFFFFF | #141416 | text on primary |
| primaryPressed | #9A4421 | #F5B896 | CTA hover/pressed |
| correction (blue) | #2A5FA0 | #8DB8E8 | wrong-word underline, note text and icon |
| correctionContainer | #E6EEF8 (border #B9CDE6) | #1C2B3D (border #34506F) | correction note |
| success | #216348 | #7CD3A0 | streak, wins, improving trend |
| barMuted / track | #CFC8BF / #E6E1DA | #3A3A40 / #2C2C31 | chart bars, tracks |
One colour, one meaning: terracotta = act, blue = correction, green = streak/progress. Red only for real errors. Nothing relies on colour alone (underline + icon, words for trends). Text pairs 4.5:1 or better.

## Type: Schibsted Grotesk only (OFL), weights 400, 500, 600, 700
Bundle the static or variable files in `res/font` (do not use the downloadable provider). Scale, golden-ratio steps 13, 21, 34 plus body: 
- display 34/38 SemiBold, tracking -0.02em (home title, summary focus line)
- screen title 24/30 SemiBold; section title 21/26 SemiBold; tutor question 24/31 Medium
- body (your words) 18/27; text 16/24; row title 17/22 SemiBold; secondary 15/22; label 14/20 SemiBold
- eyebrow 13/16 SemiBold, caps, tracking 0.08em; caption 12/16. Never below 12; body never below 16. 200% scale must not clip (tested).

## Shape and space
Pills (full round) for buttons, 12 dp for notes and fields, 28 dp sheet top corners. Page padding 24 dp. Spacing steps 8, 13, 21, 34 (golden). Targets at least 48 dp; CTA 56 dp, full width. No cards around lists: hairline dividers. No gradients except the orb.

## Layout rules
- Home: greeting + monogram, week strip (streak), one next step (full-width CTA, "Another topic"), "Your focus areas" (3 rows, tap to expand, one open), bottom tabs Home / Progress / Settings (icon + label, active has a 3 dp terracotta bar).
- Practice: top bar "Lily", streak link, overflow. One exchange in focus, correction note under your sentence with "Say it again" (48 dp). Orb zone about 200 dp at the bottom, orb 96 dp (108 while listening), wave strip above it, End session below (shipped size, 22 Dec), status above, "Earlier in this session" below.
- Bottom bars: navigationBarsPadding() + 16 dp, imePadding(). Nothing interactive in the system nav zone.
- Lists scroll inside the screen (200% text); the bottom bar and CTA stay fixed.

## Orb (the signature element)
Terracotta radial gradient. Light: #F7D6C3 → #DE8A5F (30%) → #AE5129 (72%) → #6B2F14. Dark: #FAD9C6 → #F0A27A → #C0653B → #7A3518. Highlight at 35%/30%. Glow behind (primary at 18 to 20%), one thin ring centred on the orb (+30 dp at rest, +9 dp while listening). TalkBack label "Hold to speak". TalkBack cannot hold a press, so for screen reader users a double tap starts recording and the next double tap sends it (added in PR 3, Neha). The listening timer is shown but not read out; only the state text is a live region. States: idle breathes 1 to 1.05 over 4 s; listening follows mic level and shows "Listening m:ss" with a small waveform; thinking uses a slow arc; speaking ripples. Reduce motion: static orb, state in text.

## Motion
Entrance on first open: 260 ms ease-out (cubic-bezier(.23,1,.32,1)), opacity + 8 dp rise, 40 ms stagger, most important first. Accordion 220 ms same curve. Press 0.97 scale, 120 ms. No motion on tab switches or topic changes. Everything off with reduce motion.

## Icons
One stroke family (Phosphor Regular, MIT, licence in android/licenses), 24 dp, 1.75 stroke: house, chart-bar, gear-six, microphone, pencil-simple, check, arrow-counter-clockwise, caret-down/up, x, dots-three.

## Large text and long content (tested 12 Dec, 200% simulated)
- Every screen body scrolls between a fixed top bar and a fixed bottom bar (tabs or CTA). Never a fixed-height content area.
- Practice at large text: the question and your sentence scroll above the orb zone; the orb zone grows (min 262 dp). If the font scale is above 1.3, move "Earlier in this session" into the overflow menu so the orb zone stays small.
- Icons never shrink (flex-shrink 0). Streak and trend rows wrap. Chart labels are short (day numbers).
- Tutor name in the top bar truncates with an ellipsis; names in the home greeting wrap to two lines then clip.
- Empty states are drawn: Practice first turn, Summary with no corrections, Progress first day, Settings first run (placeholders).

## Checks for Neha
Contrast light and dark; 200% font scale; TalkBack labels and live-region status; gesture and 3-button nav; reduce motion; long names (two lines, clipped); empty states (no streak, no focus areas).
