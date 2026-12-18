# Motion and feel – design

**Status:** approved by Sayed (2026-12-18).

## Intent

Make the app feel smooth, modern and native, like a polished high-end phone app. The look stays exactly as it is: same design, colours, fonts and layout. This pass adds only motion and feel. A separate "premium polish" of the look is being designed in Subframe and will come later as its own change.

## Approaches considered

1. **Compose's built-in animation APIs plus one small Jetpack library (chosen).** It uses `animate*AsState`, `Animatable`, `AnimatedContent`, `AnimatedVisibility`, `Modifier.animateItem()`, the NavHost transitions and `View.performHapticFeedback`. The only addition is `androidx.metrics:metrics-performance` (JankStats), which detects slow phones.
2. **A third-party motion library.** Rejected: Compose already covers everything, and the extra library would add weight and risk.
3. **Per-screen ad-hoc animations.** Rejected: the timings and curves would drift apart. Every screen uses one shared set of motion tokens instead.

## Decisions

- **Motion tokens:** one file, `ui/motion/Motion.kt`.
  - Curve `EaseOut = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)`. Never linear, never ease-in.
  - Durations: `Quick` 150 ms, `Screen` 250 ms, `Pill` 300 ms, `Theme` 350 ms. Nothing over 400 ms.
- **Reduce motion:** when the phone's animator duration scale is 0 ("Remove animations"), every token duration becomes 0 or near-instant, springs snap, and staggers are off. It is read once at start and on resume.
- **Slow phones:** JankStats watches frames. If the app runs below about 30 fps for about 3 s in a row, a "lite" flag switches off the extra effects (staggers and animated shadows). Text and images are never made less sharp. The flag resets on the next app start.
- **Tap feel:**
  - Android's grey ripple is removed app-wide.
  - Pressable items (buttons, cards, rows, chips, tabs) shrink to 96 % over 120 ms on press, then spring back with a small bounce over about 250 ms.
  - Only scale is animated, through `graphicsLayer`.
  - Keyboard and D-pad users still get a clear focus ring, which is drawn only when focus comes from the keyboard.
- **Haptics:** a light tick (`View.performHapticFeedback`, which needs no permission) on important taps only:
  - marking a prayer or block done
  - Start or Done on the challenge
  - Save & sleep well
  - Stop or 15 more minutes on Time's up
  - choosing an option in a pill selector

  Never on screen load.
- **Sliding pill:** one reusable selector component. A single highlight pill sits behind the options and slides to the tapped option (300 ms, EaseOut). It works in right-to-left (Arabic). It is used for:
  - the bottom tab bar
  - heat-map habit chips
  - weekday template chips
  - reminder minutes
  - block type chips
  - English / Arabic
- **Screen changes:** content fades in and slides up slightly over 250 ms; the outgoing screen fades out over 150 ms. Back navigation uses the reverse.
- **Appearing cards and list items:** the same fade-up, staggered 30 ms apart. Only the first 6 items are staggered, so the whole thing stays under about 250 ms. It runs on first appearance only, not on every scroll.
- **Content fills while moving:** screens show their content at once. Where data is still loading, placeholder shapes show and then cross-fade to the content. The screen never waits for data before it moves.
- **Expand and collapse:** the height animates smoothly and the arrow rotates.
- **Lists:** when items reorder or are removed, the others slide into place (`animateItem()` in lazy lists, keyed animation elsewhere).
- **Numbers:** the week-card counts, streaks and minutes count up or down quickly (about 300 ms) instead of jumping.
- **Messages:** one app-level message host. Messages slide up and fade out.
  - Deleting a template block or a skill removes it at once and shows "Deleted · Undo" for 5 s. Undo puts it back exactly.
  - No confirm popup is used for those.
- **Light and dark mode:** the app has no dark mode today, so there is no theme switch to animate. Adding a dark mode would be a design change and is left out. The night screens keep their fixed night colours.
- **Web-only items:** hover effects, double-tap zoom and the CSS tap highlight have no Android equivalent and are not applicable.

## Must not break

- Every screen, button and form works exactly as before, in English and Arabic, on small and large phones.
- All existing tests pass.
- Manifest permissions stay exactly as they are; haptics need no permission.
