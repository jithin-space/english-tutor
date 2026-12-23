# Lilibo: design token sheet v4 (Arjun, 22 Dec 2026). Accent: rose, chosen by Jithin 22 Dec. Replaces v3 (graphite + terracotta)
Supersedes `design-tokens-v4-DRAFT.md` and `docs/design-tokens.md` v3. Look: type-led, neutral surfaces, one accent, the drawn lily as signature, stable Material 3 parts. Images: lilibo-practice/home/summary/settings-v1.png, colour-options.png.

## One accent, one place
Change the accent in **one place** (`Accent` in `Color.kt`). Everything below that says "accent" derives from it. `onAccent` is white on light, #121615 on dark; re-check with the table if the accent changes. The lily art (bud fill, petals, icon foreground) also reads `Accent`, so a new accent recolours them. Exception: the launcher icon and the splash icon are fixed colours (`ic_launcher_*` drawables and `ic_launcher_background`), so a new accent also needs a hand edit there.

| Accent option | Light / Dark | On background | Text on accent |
|---|---|---|---|
| Rose (current) | #A3214F / #E5568F | 6.6 / 5.3 | 7.3 / 5.3 |
| Deep green | #1E6A3A / #6FD08C | 6.0 / 9.6 | 6.6 / 9.6 (streak colour becomes teal #0B6B70 / #4FC3BD) |
| Plum | #6E2A63 / #D68CCB | 8.7 / 7.4 | 9.7 / 7.4 |
| Teal | #0B6B70 / #4FC3BD | 5.6 / 8.6 | 6.3 / 8.6 |
Rule: accent on background at least 4.5:1, onAccent on accent at least 4.5:1, and accent must not equal the success or correction hue.

## Colour (light / dark)
| Role | Light | Dark | Compose slot |
|---|---|---|---|
| background | #F4F3F0 | #121615 | background, surface |
| surface | #E9E7E3 | #1D2321 | surfaceVariant, secondaryContainer, surfaceContainer* |
| outline | #807C77 | #86918C | outline (control edges, 3.7 / 5.6) |
| divider | #D9D6D1 | #2A312F | outlineVariant (decorative) |
| onSurface | #17191A | #ECEFED | onBackground, onSurface |
| onSurfaceVariant | #55595B | #A9B2AE | onSurfaceVariant, secondary |
| accent | Accent | Accent | primary |
| onAccent | #FFFFFF | #121615 | onPrimary |
| correction | #2A5FA0 | #8DB8E8 | tertiary, onTertiaryContainer |
| correctionContainer | #DDE8F7 | #1C2B3D | tertiaryContainer |
| success | #216348 | #7CD3A0 | `TutorTheme.colors.success` |
| track | #E9E7E3 | #1D2321 | wave track, ring track |
| error | #B3382C | #FFB4AB | error |
Dynamic colour OFF. No gradients, no glow, no pink containers. Selected segment/tab uses ink (onSurface), not accent; the accent marks one filled main action per screen, links, the wave, the lily and the "you said" rule.

## Type: Schibsted Grotesk (static, bundled)
- question and display: 34/36, weight 800, tracking -0.035em, **auto-shrinks to a floor of 24/27 for long text** (Kiran: confirm Compose auto-size support).
- screen title 30/32 Bold; section title 21/26 SemiBold; row title 17/22 SemiBold; body 17/26 (your words); text 16/24; secondary 15/22; label 13/18 SemiBold; eyebrow 11-12/16 ExtraBold caps, tracking 0.1em; caption 12/16. Never below 12; body never below 16. No clipping at 200%.

## Shape and space
Segmented group: pill ends, 6 dp inner corners. Tonal buttons, chips: pill. Main action: pill, 56 dp, full width. Fields: 12 dp with a 1.5 dp edge. No cards; hairline dividers; "you said" and "next time" use a 3 dp left rule. Spacing 8, 13, 21, 34. Page padding 22 dp. Targets 48 dp minimum.

## Talk button (Practice)
130-150 dp circle, 2 dp `outline` ring, `background` fill. Mic drawn in onSurface with two petals in `Accent` (a Canvas path, no MaterialShapes). Fixed states, no morph:
- idle: mic with petals; label under: **Hold to talk**.
- listening: petals wider, wavy level line above (stable `WavyLinearProgressIndicator`), status "Listening m:ss", label under: **Release to send**. In TalkBack toggle mode the label reads **Tap to send**.
- thinking: slow `Accent` arc on the ring, status "Thinking…", label back to "Hold to talk".
- speaking: bud only (no mic), status "Lily is speaking".
Reduce motion: no arc or wave animation; the state text changes only. TalkBack: "Hold to talk" with the state announced.

## Motion
Entrance 260 ms ease-out, 8 dp rise, 40 ms stagger; press 0.97 for 120 ms; wave follows mic level; no motion on tab switches; all off with reduce motion.

## Icons
Phosphor Regular 24 dp, 1.75 stroke (unchanged). The lily is custom art in `res/drawable` (vector).

## App icon and splash (see app-icon-options.png, splash-screen.png)
- Adaptive icon: `background` = solid colour, `foreground` = art inside the 66 dp safe zone of 108 dp, `monochrome` = single-colour silhouette for themed icons. Replace the blue `ic_launcher_background` (#2E5E8C). SVG sources: `design/lilibo/icon/option{1,2}-{background,foreground,monochrome}.svg`.
  - Option 1: rose lily fan on #121615. Option 2: drawn bud and leaf (ink #17191A + Accent) on #F4F3F0.
- Splash: Android's standard `core-splashscreen`. Theme `Theme.SplashScreen` with `windowSplashScreenBackground` = `background` (light #F4F3F0, night #121615 via `values-night`), `windowSplashScreenAnimatedIcon` = the icon foreground, `windowSplashScreenIconBackgroundColor` = the icon background (so the icon shows in a circle). No branding image, no extra delay: call `installSplashScreen()` and do not set a keep-on-screen condition unless the first screen truly needs data.

## Files Kiran changes (one PR for tokens, then one per screen)
`ui/theme/Color.kt` (Accent + colours), `ui/theme/Type.kt` (weights, auto-size), `ui/components/Orb.kt` (replaced by the talk button), `res/values/colors.xml`, `res/values-night/`, `themes.xml` (splash), launcher icon drawables, `docs/design-tokens.md`, `docs/design-guide.md`.
