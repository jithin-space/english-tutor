# Lilibo design tokens v5 (Arjun, 24 Dec 2026; Jithin chose palette B)
**The token file wins.** This file replaces v4's colour, error, correction and chart rules. Old pictures (v1 to v4 drawings, Progress, Home kinds, choosers sheet) may still show blue, pink tints and bright pink text or borders: build from these tokens, not from the pixels. Look at `lilibo-palette-dark-ab.png` (row B), `lilibo-palette-light-ab.png` and `lilibo-colour-rule-v1.png`. Drawing only, nothing tested on a device. Typography, shape, spacing, motion, icons and the talk-button states stay as in v4.

## The rule
Neutral surfaces and text. **One rose element per screen: the main action** (filled pill, or the talk ring on Practice). Links, labels, eyebrows, tabs, icons, ticks and chosen borders are neutral. Green only for done or fixed. Red only for errors. **No blue anywhere.** No tinted (pink, wine, blue) fills.

## Colour (light / dark)
| Role | Light | Dark | Compose slot |
|---|---|---|---|
| background | #FAF6F0 | #151312 | background, surface |
| surface | #EFE9DF | #1F1C1A | surfaceVariant, surfaceContainer* |
| outline (control edges) | #857D74 | #8F8880 | outline (3.8 / 5.3 on background) |
| divider (decorative) | #DDD6CB | #302B28 | outlineVariant |
| onSurface | #1B1A18 | #F1EDE7 | onBackground, onSurface |
| onSurfaceVariant | #665F58 | #B0AAA3 | secondary text (5.8 / 8.1; 5.2 / 7.4 on surface) |
| accent | #A3214F | #D67498 | primary (6.75 / 6.0 on background) |
| onAccent | #FFFFFF | #17110F | onPrimary (7.3 / 6.1 on accent) |
| error | #C5221F | #F4504E | error (5.4 / 5.4); replaces #B3382C / #FFB4AB salmon |
| success (done, fixed) | #216348 | #7CD3A0 | `TutorTheme.colors.success` |
| chosen fill | #E6DFD3 | #272220 | neutral lift, never tinted |
| pressed fill | #DCD3C5 | #322C29 | one step stronger than chosen |
| chosen edge | #1B1A18 | #D9D4CD | = onSurface family, 2 dp (16 / 12.6) |
| disabled | 40% alpha on the same colours | | |
Delete the `correction` and `correctionContainer` roles (blue). Corrected words: onSurface, weight 800, 2 dp underline; the wrong word: onSurfaceVariant with strike-through. Dynamic colour OFF. No gradients, no glow.

## Chosen, pressed, error (choosers, PR 319, `ui/components/Chooser.kt`)
Chosen: 2 dp chosen edge + tick/badge in onSurface + chosen fill + bold label. Not chosen: 2 dp outline edge, surface-free background. Pressed: pressed fill. Error: error edge + error helper text with icon, no fill. Tint percentages (15% / 25%) are replaced by the solid fills above. The switcher's chosen pill = onSurface fill with background-colour text and a tick (as drawn).

## Status tags and lilies
Tags (Working on it, Came back, Fixed): neutral 1.5 dp outline, onSurface text, icon (pen / replay / tick) plus the word; only **Fixed** uses success for the tick. Lilies: neutral line art; only the bloom is success green. Never colour alone.

## Charts
Older bars: onSurfaceVariant at solid #6B655F (dark, 3.2 on background) / #948C82 (light, 3.1 on background). **Newest bar: onSurface** (#F1EDE7 / #1B1A18), no rose. Share bar (Talking share): "you" part onSurface, rest the older-bar colour. Weekly dots: done = success fill with tick, empty = outline. Target lines: dashed divider colour.

## Talk button and faces
Talk ring (Practice, idle): 2 dp **accent**, the screen's one rose element; mic onSurface, petals accent. Listening: petals wider, level line onSurface. Thinking: slow arc in onSurface on a `divider` track. Speaking: bud only, ring in outline. Ring around the tutor's face (Home, Practice, Progress pill): 2 dp `outline`, never rose. The learner's speech bubble: neutral `surface` fill, 2 dp outline edge, no pink tint, label "YOU SAID" onSurfaceVariant.

## Where rose is allowed
Home: "Start talking". Practice: the talk ring. Summary: the pinned next-step button. Progress: "Practise: ..." button. Settings: none (primary action absent; Sign out is neutral text; destructive window uses error). Windows (sheets): the single confirm button. Back arrows, tabs (selected = onSurface text and a neutral pill), Change/Rename/See details links: onSurface, weight 800.

## Icon and splash (still fit; no redraw)
App icon stays fixed: light #F4F3F0 mark on solid #A3214F (not the softer UI rose; light and dark launcher unchanged). Splash: `windowSplashScreenBackground` = background (light #FAF6F0, `values-night` #151312); the icon sits in the rose circle #A3214F as before. On dark the circle against #151312 is 2.6:1, which is fine for a filled shape with a high-contrast mark inside (mark on rose 7:1).

## Files Kiran changes
`ui/theme/Color.kt` (all values above; remove correction colours and blue uses), `ui/components/Chooser.kt` (solid fills, error), chart components (Progress), talk button ring, tutor face ring, status tags, `res/values/colors.xml`, `res/values-night/colors.xml`, splash background, `docs/design-tokens.md`.
