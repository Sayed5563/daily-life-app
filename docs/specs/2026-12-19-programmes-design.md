# Project 2 — Programmes and online content packs

Approved by Sayed on 2026-12-19 in conversation, and from the Subframe mockups on
canvas "App screens" (project 4c532a5918d4): "Programmes · Grow"
(daddac6e-274d-4d68-87e6-50d3ae6c0eb2), "Programmes · Programme page"
(495f5c13-5027-4537-a6fb-c14a551cb733), "Programmes · Start"
(601a431a-a935-4487-a269-605b51956370), "Programmes · Finished"
(36365c33-c6fa-4905-aea2-a139145220b8). Read their code with the Subframe tools
for exact values; this doc is the binding summary. They use the New look A system
(docs/specs/2026-12-19-new-look-a-design.md), already built.

## Why

Sayed: the challenges are "okay" but he wants "something more organised, something
that there is an effort in it", "more realistic". He liked the Rajab table
(rajabyoon.com): a plan you follow day by day and a calendar that fills in. The app
is for him and his friends and family, so content must be good without him writing
it, and must keep coming without an app update.

This is project 2 of 4 (then: Learn tab; "make it mine" onboarding).

## Goals

- Multi-day **programmes** with a real daily task, why it matters, a tip, a level
  and a calendar that fills in honestly.
- Up to **3 programmes at once**, shown on Today and in Grow.
- A **badge** for finishing well; badges shown in Me.
- **Content online**: new programmes appear from a free public library without an
  app update; a starter set is built in, so it works offline from the first open.
- Remove the religious challenge ideas.

## Non-goals / anti-goals

- No Islamic or religious content in programmes or ideas (prayer times and ticks stay).
- No accounts, no uploads, no analytics: nothing personal ever leaves the phone.
  The only network call is downloading the public library.
- No Learn tab, lessons, quizzes or skill paths (project 3); no onboarding (project 4).
- Must not punish: missing a day never resets or deletes anything.
- Must not become a to-do list: hard limit of 3 active programmes.

## Decided with Sayed

- **Missed days — "honest calendar".** Days move with the calendar. Day N is the
  Nth calendar day since the start date (start day = day 1). A day counts as done
  only if Done was tapped on that day. A missed day stays empty (dashed). The
  programme ends after its last day whatever happened; result "N of D done".
- **Badge** at 80% or more: needed = ceil(0.8 × D) (7 days → 6, 14 → 12, 30 → 24).
- **Up to 3 active** programmes at once.
- **Starter set (8):** Wake up early; No Shorts in bed; Gaming only in its time slot;
  Read every day; Get fit (walk building up to a run); Drink water and sleep on time;
  Learn to type faster; Call family or a friend each week.
- **Delivery (option B):** public library downloaded and cached; starter set bundled.
- **Remove** the challenge ideas `dua` and `memorise-verse` (the only religious ones).

## My proposals Sayed accepted ("go ahead" on the playback)

- Each programme has **3 levels** (easy/medium/hard); you pick one when starting;
  the level changes the daily target.
- Optional **daily reminder** at a time you pick when starting (defaults to a
  sensible time per programme, e.g. 22:30 for "No Shorts in bed"); you can turn it off.
- **Done** asks for a note or photo; both optional ("Skip").
- You can **stop early**; it stays in history as "stopped on day N", no badge.
- The random daily idea stays as a small green line at the bottom of Grow.

## Screens (see mockups)

**Grow**: title; "My programmes" with "N of 3"; the first active programme as a
hero card in its area colour (topic · level, "Day d of D" chip, title, "Today: <task>",
a strip of D dots: filled = done, faint = missed, outlined = today, dim = future,
"x done · y missed"); other active ones as white rows (icon circle, title,
"Today: … · done ✓" when done, "done/D" in area colour). Then "Start a programme":
topic filter pills (All + topics present) and library rows (icon circle, title,
"D days · Topic · Easy to hard"). Then "My skills" (unchanged, project 1 look). Then
the random idea as a small green line ("Quick idea for today: … · Do it") which opens
the existing challenge flow. Past challenges stay.

**Start a programme**: back; icon circle; title; "D days · Topic"; the "why" paragraph;
"Pick your level" with three selectable cards (level name + that level's target);
"Daily reminder" row with a time pill (tap to change, or switch off); the badge rule
line ("Finish 12 of 14 days to earn the badge. Missed days stay on your calendar.");
black "Start" pill. If 3 are already active, Start is disabled with the reason; if
this programme is already active, the page opens that run instead.

**Programme page**: hero header in area colour (back, "Topic · Level · D days",
title, big "done / days so far", "Day d of D" chip); "Today · Day d" card with the
task, a tinted "Why it matters" box and a grey "Tip" box, black **Done** and tinted
**Add note or photo** (after Done: "Done ✓" state with Undo for the day, and the
note/photo can still be added or edited that day); "Your D days" calendar grid,
7 per row (filled = done, dashed = missed, outlined = today, grey = future; tap a
past day to see its note/photo); "Your notes" list (newest first, photo thumbnail
or tick, "Day n · <task short>", note text); "Stop this programme" quiet link with
a confirm.

**Finished** (shown once, the first time the app is opened after the last day, and
reachable again from history): area-colour full screen, badge (if earned) or a calm
"Finished" mark, title (badge name), "You finished <programme> (<level>)",
"done / D days done", "notes and photos" count, "Try <next level>" (if not hard) and
"Back to Grow".

**Today**: one compact card per active programme in the dashboard (between the
challenge card and Up next): icon circle, title, "Day d of D", today's task, Done
circle (same behaviour as the programme page Done, note prompt included).

**Me**: a "Badges" card: earned badges as round medals in their area colour with
name and date; empty state if none. History of finished/stopped runs is reached
from here ("All programmes").

## Content format (public library + bundled copy)

- Library = the bundled folder `app/src/main/assets/content/` in the app repo
  `Sayed5563/daily-life-app`, which Sayed made **public** (decided 2026-12-19,
  instead of a separate content repo). Files served from
  `https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/…`.
  Updating content online = committing changes to that folder on `main`; the
  next build bundles the same files.
- `index.json`: `{ "schema": 1, "programmes": [ { "id", "version", "file" } ] }`.
- `programmes/<id>.json`: id, version, topic (sleep|screens|body|mind|skills|people),
  area colour key (one of the app's areas), icon key, days (7|14|30),
  title/why/badgeName in `en` and `ar`, three levels each with a `target` text (en/ar)
  and an optional reminder default time, and `days`: a list of D entries each with
  `task`, `why`, `tip` in en/ar. Task text may contain `{target}`, replaced by the
  chosen level's target. A day entry may also have per-level overrides.
- The same files are bundled in `app/src/main/assets/content/` (the starter set).
- The builder writes all 8 programmes in English and simple Modern Standard Arabic:
  realistic, specific, progressive day by day (not the same task 14 times), no
  religious content, no medical claims beyond common sense.

## Fetching and caching

- Needs the INTERNET permission (new). No new libraries: use the platform HTTP client.
- At most once per 24 h, when the app comes to the front and the phone is online,
  download `index.json`, then any programme whose version is newer than the cached
  one; validate (schema number, required fields, both languages, D entries) and
  store in app files. A file that fails validation is ignored and the old copy kept.
- Library shown = bundled ∪ cached, newest version per id wins. Unknown `schema`
  → ignore the download entirely and keep using what we have.
- No error is ever shown for a failed download; a small "Library updated" message
  is optional (builder's call).

## Data

- Room schema v1 → **v2** with a real migration (no destructive fallback); existing
  data kept. New tables: a run (programme id, level, start date, reminder time or
  none, state active/finished/stopped, stopped day, end acknowledged) and a run-day
  record (run, day number, date, done, note text, photo file name).
- **Snapshot**: when a run starts, the full programme JSON at that moment is saved
  with the run, so a library update or removal never changes a running or finished
  programme.
- **Photos**: picked with Android's photo picker (no storage permission); the app
  copies a downscaled JPEG (long edge ≤ 1600 px) into its private files and stores
  the file name. Deleting a note deletes its photo file. Photos are never uploaded.

## Reminders

- One notification per active run at its reminder time, only if today is not yet
  done; tapping opens the programme page. Uses the app's existing alarm and
  notification setup (rescheduled with the others on boot/time change). Turned off
  automatically when the run ends.

## Constraints

- English and Arabic throughout, RTL correct (calendar grid and dot strip mirror).
- Android 8+. New look A tokens and components only; no hard-coded colours.
- Existing tests keep passing; new logic (day numbering, done/missed counts, badge
  threshold, 3-active limit, content validation and merge, migration) is unit-tested,
  plus Compose tests for start → done → calendar and the 3-active limit.

## Approaches considered

1. **Public GitHub repo of JSON files, fetched raw and cached; same files bundled (chosen).**
   Free, simple, no server, works offline.
2. Content only inside the app, updated with app releases — rejected: Sayed chose online.
3. Zipped content packs as releases — rejected: more moving parts for no gain at this size.

## Left to the builder

Exact copy of all programme content; badge names and icons per programme; default
reminder times; the dot/calendar styling details beyond the mockups; whether to show
"Library updated"; history screen layout (simple list).

## Calls made after the builder check (my calls; Sayed can overrule)

- **Day boundary:** a programme day runs from 04:00 to 03:59 the next morning
  (local time), so ticking "No Shorts in bed" at 00:30 counts for the night before.
  Run-day records store the programme day number and that "programme date". A time
  zone or clock change just uses the phone's current local time; nothing is redone.
- **No back-filling:** only the current programme day can be ticked (and un-ticked).
  Past days are fixed. After the last day the run becomes finished; this is detected
  whenever the app opens or a reminder fires, and the Finished screen shows on the
  next open.
- **Start today or tomorrow:** the Start page has two pills, "Today" and "Tomorrow";
  it defaults to Today before 18:00 and Tomorrow from 18:00, except programmes whose
  task is done at night (their content marks `nightly: true`), which default to Today.
- **Levels and overrides:** D is the same for all levels. A day entry may carry
  `levels.easy|medium|hard` objects that replace any of `task`, `why`, `tip` for that
  level; anything not overridden falls back to the day's own text with `{target}`.
- **Icons and colours:** a fixed set of icon keys bundled in the app (e.g. sun, phone,
  gamepad, book, run, water, keyboard, phone-call, plus a few spares). An unknown
  icon key falls back to the topic's default icon; an unknown area key falls back to
  the topic's area. An unknown topic shows only under "All". Topic pills are localised
  and shown in a fixed order: Sleep, Screens, Body, Mind, Skills, People.
- **Reminders:** one time per programme default (level may not change it), editable
  at start and on the programme page. Uses the existing exact-alarm and notification
  setup and permissions (USE_EXACT_ALARM and POST_NOTIFICATIONS are already in the
  app); the receiver checks the database and only notifies if today is not done.
- **Runs:** the same programme can't be active twice. A finished or stopped programme
  can be started again (any level), using the newest library version; each run is
  kept in history. "Try next level" starts a new run at the next level.
- **Badges:** one medal per earned run (so Easy and Hard of the same programme are two
  medals), showing the badge name, level and date.
- **Deleting:** runs are never deleted from the app in this project; a note or photo
  can be edited or removed on its own day only. Photos stay until their note is removed.
- **Digits and dates:** follow the app's current behaviour in Arabic.
