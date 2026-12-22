# Design guide (one page)

Source of truth for tokens: `docs/design-tokens.md` (v3). Specs per screen live with the issues. Approved look: graphite + terracotta, one typeface, no gradients except the orb.

**Colour roles (one colour, one meaning).** Terracotta = the main action and eyebrows only. Blue = a correction (underline, note, changed words). Green = streak, wins, improving. Red = real errors only. Light and dark follow the system; dynamic colour is off. Text pairs 4.5:1 or better; nothing relies on colour alone (add an icon or a word).

**Type.** Schibsted Grotesk only (400-700). Display 34/38, screen title 24/30, section 21/26, row title 17/22, body 16/24 (never below), secondary 15/22, label 14/20, eyebrow 13/16 caps, caption 12/16 (never below). Must not clip at 200% font scale.

**Space and shape.** Steps 8, 13, 21, 34 dp; page padding 24 dp. Pills for buttons, 12 dp for fields and notes, 28 dp sheet top corners. Touch targets at least 48 dp; the main button is 56 dp, full width. Lists use hairline dividers, not cards. Bottom bars use `navigationBarsPadding()` plus 16 dp and `imePadding()`; nothing interactive in the system nav zone. Every screen body scrolls between a fixed top bar and fixed bottom bar.

**Components.** Orb (hold or double-tap to talk, one per screen, 96-108 dp on Practice), `PrimaryButton`, secondary outline pill, text button, chips (48 dp target), bottom sheet, status banner (icon + words, live region), correction note (blue container), week strip, ring, tabs (Home / Progress / Settings, 3 dp terracotta bar on the active one). Icons: Phosphor Regular, 24 dp, 1.75 stroke, always with a content description unless decorative next to text.

**Motion.** Entrance 260 ms ease-out (opacity + 8 dp rise, 40 ms stagger); accordion 220 ms; press 0.97 for 120 ms. None on tab switches. Everything off with reduce motion, and state is then shown in text.

**Tutor name and avatar.** Default name Lily, customisable in Settings; the name shows in the Practice top bar and truncates with an ellipsis. The avatar is a monogram of the first letter of the name on the surface colour, never a face or stock photo. The learner's Home monogram is the first letter of their name.

**Copy.** Plain words, short lines, one idea each. Errors say what happened and what to do next; no stack traces, codes or raw URLs. Empty states are written, not blank.

**Checks before review (Neha).** Contrast light and dark; 200% font; first-launch Connect screen and QR scan; TalkBack order and live regions; 3-button and gesture nav; reduce motion; long names; empty states; rotation.
