# Project 1 — New look A ("colourful", Samsung Health style)

Approved by Sayed on 2026-12-19 from the Subframe mockups on canvas "App screens"
(project 4c532a5918d4): "New look A · Colourful (Samsung Health style) · Today"
(9abb2f04-c1b1-48fd-8e28-f36dad35a01a), "New look A · Grow"
(cf806d13-d8c7-4460-8d55-aff9608c3d0c), "New look A · Me"
(79359906-4a60-43ef-8671-5650b35c358e). Read their code with the Subframe tools
for exact values; this doc is the binding summary.

## Why

Sayed: "when I get to the app, it looks cheap, I want it to look attractive …
premium and professional". He named Samsung Health as the look he likes (mixed
colours) and chose direction A over an emerald/gold one.

This is project 1 of 4 (then: programmes + online content packs; Learn tab;
"make it mine" onboarding). Project 1 changes the **look and the Today layout
only**; no new content, no new data, no behaviour changes.

## Goals

- The app looks premium and colourful the moment it opens.
- Each area of life has its own colour everywhere, so the app is learned by colour.
- Today reads as a dashboard: what's next and how the day is going at a glance,
  with the full timeline one tap away.

## Non-goals / anti-goals

- No programmes, lessons, Learn tab, onboarding questions or online content (later projects).
- No dark mode.
- Night screens (BlockScreen, UnlockScreen, NightReadingScreen, TimeUpScreen) keep
  their dark look and every guarding behaviour (60 s wait, typed sentence, Back ignored, …).
- No change to prayer times, alarms, lock rules, limits or stored data/schema.
- Must not feel noisy or childish: colour is in accents, icons, rings and one hero
  card per screen, on a calm light-grey background.

## Visual system

- Background `#F2F3F7`; cards white, radius 24 dp (rows 20 dp), soft shadow
  (≈ 0,2,10 dp, `#14161C` 5%). Hero cards radius 28 dp with a coloured shadow of
  their own colour (≈ 0,12,32, 25%).
- Ink `#14161C`; secondary text `#6B7280`; muted `#9CA3AF`.
- **Area colours** (strong / tint):
  - Prayer — indigo `#4F46E5` / `#EDE9FE` (lighter step `#A5B4FC`, `#E0E7FF`)
  - Study & focus (STUDY, WORK) — teal `#0D9488` / `#CCFBF1`
  - Gaming & limits — orange `#EA580C` / `#FFEDD5`
  - Reading (READING, NIGHT_READING, books) — pink `#DB2777` / `#FCE7F3`
  - Grow, challenges, skills default — green `#16A34A` / `#DCFCE7`
  - Other block kinds get a sensible colour from a small fixed set (e.g. cyan
    `#0891B2`, amber `#B45309`, slate `#4B5563`), defined in one place.
- Primary buttons and the selected bottom tab: black `#14161C` pill with white
  text/icon. Secondary buttons: tinted pill.
- Type: existing fonts. Screen titles Inter Tight 30 sp bold; card titles 18–20 sp
  bold; big numbers Inter Tight 26–44 sp bold; labels 13 sp semibold.
- Icons sit in round tinted circles (36–40 dp) in their area colour.
- Rings: circular progress (track = tint, arc = strong colour, round caps).
- All values live in the theme files (Color/Elevation/a new area-colour map); no
  hard-coded colours in screens.
- Existing motion layer (press scale, pills, staggers, Undo, Lite mode, reduce
  motion) stays and is applied to the new pieces.

## Screens

**Today (dashboard)**, top to bottom:
1. Greeting ("Good morning/afternoon/evening", no name unless one is already
   stored — there is none today, so just the greeting) and the date; EN/عربي switch
   kept in the header.
2. Indigo hero card: "Next prayer · <slot>", countdown, "at HH:MM in <place>", ring
   showing progress through the current gap (existing `progress`).
3. Four tiles in a 2×2 grid, each icon + label + big number + thin bar:
   - Prayers: marked today / slots today.
   - Focus: minutes of STUDY/WORK blocks marked done today (bar vs planned).
   - Gaming left: limit minutes minus used today (from limit records; bar = used share).
   - Reading: pages logged today (bar vs a simple daily target, e.g. 20, or hidden bar
     if no target exists — builder's call, keep it honest).
   A tile whose area has no block today still shows (0 / dash), never crashes.
4. Today's challenge card (existing ChallengeSession), in the green style.
5. "Up next": the next three timeline items (prayers and blocks) as rows with a
   tinted icon circle, title, time/duration and the existing done circle; "Full day"
   link opens the full timeline.
6. Existing warnings/notices keep a visible place (above the tiles).

**Full day**: the existing full timeline (Now line, day end, Add block), restyled
in A. Reached from "Full day"; Back returns to Today. Adding/editing blocks works
as now.

**Grow**: title + subtitle; big green challenge card (Start white pill, "Another
idea" translucent pill, "N this month" chip); "My skills" with a black "+ Add"
pill; each skill as a white card with a coloured progress ring, name, "Next: …",
and "done/total" in its colour; past challenges as rows with a green tick circle
and the note. Existing empty states restyled.

**Me**: title + week range, streak chip (orange flame); indigo hero "Prayers on
time n / m" with ring and comparison to last week if available (omit the line
otherwise); Gaming and Reading tiles; month grid card with the sliding pill
selector and rounded squares in the selected habit's colour scale; Settings card
with a tinted icon tile per row and chevrons.

**Everything else** (settings pages, setup flow, permission guide, add/edit block
sheets, skill screen, add-skill sheet, book sheet): same backgrounds, cards,
radii, buttons, area colours and icon circles.

**Bottom bar**: Today (home icon), Grow (target icon), Me (user icon). Selected
tab = black pill with white icon, bold label; others muted grey. Sliding pill
behaviour kept.

## Constraints

- English and Arabic, RTL mirrored correctly; new strings in both languages.
- Works on Android 8+ (shadows faint below API 28 is acceptable).
- No new dependencies; no schema change; no INTERNET permission yet.
- All existing tests keep passing; add tests for the new Today tiles' numbers and
  the Full day navigation.

## Approaches considered

1. Restyle in place, keep the long timeline as Today — cheapest, but doesn't fix
   "looks cheap" on first open.
2. **Dashboard Today + full timeline one tap away, area-colour system across the
   app (chosen)** — matches the approved mockups.
3. Full rewrite of screens — needless risk; behaviour must not change.

## Left to the builder

Exact greeting time boundaries; the colour for each remaining BlockKind from the
fixed set; the reading-tile target; how "Up next" picks items at the end of the
day (e.g. show tomorrow's first prayer or a calm "Day done" card).

## Calls made after the builder check (my calls; Sayed can overrule)

- **Tile numbers are computed in TodayViewModel** and added to `TodayUi`
  (e.g. `focusDoneMin/focusPlannedMin`, `gamingUsedMin/gamingAllowanceMin`,
  `readingPagesToday`), from the logs it already loads, so they are unit-testable.
  This is display only; no stored data or rules change.
- **Prayers tile:** counts any mark today (on time or late) over the day's prayer
  slots as the app already defines them (Fajr, Dhuhr+Asr, Maghrib+Isha — no
  sunrise). Me keeps "on time".
- **Focus tile:** planned = summed duration of today's STUDY and WORK blocks
  (anchored and `afterDayEnd` included); done = those marked done. Bar capped at 100%.
- **Gaming left:** allowance = summed `limit` minutes of today's blocks that have a
  limit; used = summed `usedMinutes` (which already includes overtime) of today's finished limit
  records (a running session counts once it finishes). Shows "N min left"; at or
  past the allowance shows "0 min left" with "+N over" in orange; no limited block
  today shows "No gaming planned".
- **Up next:** the next three items that are not done, in time order, including
  one that has started but isn't done. Done circle reuses the existing actions
  (`toggleDone` for blocks, the prayer tap with its on-time question for prayers).
  When nothing is left today: a calm "Day done" card with tomorrow's Fajr time.
- **Full day:** a new route in AppNav opened from Today; bottom bar stays visible;
  Back returns to Today. Test it with a Compose navigation test.
- **Me "vs last week" line:** shown only if a cheap read-only query for the
  previous week fits; otherwise omitted. No schema change either way.
- **Arabic:** the builder writes it (simple Modern Standard Arabic); digits keep the
  app's current behaviour.
