# Premium polish — design

Approved by Sayed on 2026-12-18 from the Subframe mockups "2 · Today — polished"
and "4 · Grow — polished" (project 4c532a5918d4, canvas "App screens").

## Intent

Make the app look calmer and more premium **without** changing its colours, fonts
or layout. Same screens, same order, same palette (Slate, Sand, Dusk, Ground,
Surface, text colours). Only depth, spacing, corners and a little warmth change.

Non-goals: new screens, new colours in the palette, a dark mode, new fonts,
moving things around.

## Rules

1. **Floating cards, not outlined cards.** Remove the thin grey `Border`
   outline from white cards and give them a soft two-layer shadow instead:
   a 1 dp tight shadow plus a ~6–10 dp blurred shadow, both from TextPrimary
   (#1F2433) at very low alpha (≈4% and ≈5–8%). Put the values in one place
   (`ui/theme/Elevation.kt` or similar: `CardShadow`, `HeroShadow`) and reuse
   them. Use `Modifier.shadow(..., spotColor/ambientColor)` so it renders on
   API 28+; it must still look fine as a plain card where shadows are faint.
   The coloured left edge on Today's blocks stays.
2. **Corners.** One scale: list rows/blocks 16 dp, feature cards (daily
   challenge, skill path, header panels) 20–24 dp, chips/buttons stay as they
   are now. Use the same shape constants everywhere.
3. **Breathing room.** Card inner padding vertical 12 → 14 dp; gaps between
   timeline blocks 8 → 12 dp; screen side padding 16 → 20 dp; space between
   sections 24 → 32 dp.
4. **Next-prayer header (Today).** Rounded bottom corners (28 dp) and a soft
   shadow under it. Over the Slate fill, draw two faint radial glows: Dusk
   (#C98A6B) at ~25% alpha from the top-right corner and Sand (#E8DCC4) at
   ~12% alpha from the bottom-left, both fading to transparent by ~55–60% of
   the radius. Subtle, not a gradient wash.
5. **Daily challenge card (Grow, Slate card).** Same two glows, 24 dp corners,
   a slightly deeper shadow tinted with Slate. "Start" button gets a soft Sand
   halo shadow.
6. **Prayer blocks on Today (Slate rows).** Slightly deeper Slate-tinted
   shadow so they read as the anchors of the day.
7. **Quieter icons.** Activity icons in Today's rows go 20 → 18 dp and use a
   lighter grey (#8B93A1) so the names lead.
8. **Bottom bar.** Replace the top divider line with a soft upward shadow.
9. **"Next step" row (Grow skill path).** 16 dp corners, a fine inner edge of
   Dusk at ~15% alpha.
10. **Empty states.** Where a list can be empty (Grow with no skills, Today
    with no blocks, reading shelf, Me stats with no data), show a centred
    soft icon in a tinted circle, one friendly line in TextPrimary and one
    hint line in TextSecondary, with the action as a text button. Use the
    existing strings where they exist; new strings need EN and AR.
11. **Same treatment on other screens.** Me, settings pages, setup screens,
    skill screen and sheets use the same card shadow, corners and spacing so
    nothing looks old next to Today/Grow. Night screens (block, unlock,
    night reading, time-up) keep their dark look; only corners/spacing align.

## Constraints

- No layout or colour changes beyond the above; RTL must still mirror
  correctly (glows mirror with layout direction is fine either way).
- Keep everything working with the motion work (press scale, staggers,
  Lite mode). In Lite mode the shadows may be static (no animated shadow).
- No new dependencies.
- All existing tests pass; add a small test that cards no longer draw the
  outline border where practical, otherwise rely on screenshot-free checks.
