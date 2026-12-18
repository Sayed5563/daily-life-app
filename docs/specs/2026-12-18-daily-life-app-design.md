# Daily Life App — Design

Date: 2026-12-18
Status: approved by Sayed (2026-12-18); build plan in docs/plans/2026-12-18-daily-life-app-plan.md

## Intent and why

A personal Android app for one person (Sayed) to take back his time from
gaming, YouTube and Shorts, and spend it on the life he actually wants:
running, study, prayer on time, reading, cooking, learning new things, and
time with friends.

Three traps it has to beat:

1. **Laptop gaming with no stop.** He starts playing and loses the whole day
   until night. The problem is stopping, not starting.
2. **Boredom → YouTube.** Free time with no plan gets filled by YouTube.
3. **Bedtime Shorts.** Tired, low effort, endless scrolling before sleep.

So the app has three jobs: **interrupt** (stop long sessions), **offer
something better** (a plan and small worthwhile things to do), and **wind
down** (lock YouTube at bedtime, reading instead).

Success: most days follow the shape he wants, prayers are never late,
gaming ends when planned, and nights end with a book instead of Shorts.

## The day he wants (the shape the app supports)

- Morning: run → shower → something useful (university study or cleaning).
- Prayer three times a day, never late. Prayers are the backbone of the day.
- Daytime: read his book; a few hours of gaming with a real stop; sometimes
  cooking or going to the centre.
- Learn something new, a little every day.
- Night: series with friends, then read a book before sleep, then sleep.

Not identical every day; the app must allow variation.

## Update: for friends and family too (agreed with Sayed)

The app is also given to Sayed's friends and family. They are all Muslims
who pray three times a day, following the same method. Anyone handed the
app must be able to use it without asking Sayed.

- **Prayers stay the backbone, built in:** three slots and the Sistani
  (Ja'fari) method are the defaults, so nobody has to choose a method. Setup
  only finds their city by GPS (or lets them type it), and each prayer can
  still be nudged by a few minutes.
- **Simple setup**, one question per screen, in plain words: language →
  location → pick a ready-made day (Student, Worker, Weekend) → bedtime and
  apps to lock → permissions.
- **Guided permissions:** the app-lock (Accessibility) and Samsung battery
  steps get a picture-by-picture guide inside the app, since that's where
  people get stuck.
- **Three tabs, not four:** Today · Grow (My Skills + Daily challenge) · Me
  (progress + settings). Night reading opens by itself at bedtime.
- **Plain names:** "Today's 15" is called **Daily challenge**. The gaming
  timer becomes a **Time limit** that can be put on any block.
- **Look:** design B (calm "sky" timeline, EN/عربي switch) is the base style.
- **Install:** each person installs the APK file; the setup guide explains
  this too. Play Store release stays out of scope.

## Goals

1. **Today screen** — the day as a timeline built around the three prayer
   times, with his routine blocks placed around them. Each block can be
   checked off.
2. **Prayer times** — calculated automatically from the phone's location.
   A reminder before each prayer (default 15 minutes before, adjustable)
   and a notification at prayer time. Reminders must fire on time even
   when the phone is asleep.
3. **Routine blocks** — editable list of activities (run, shower, study,
   cleaning, reading, cooking, centre, series with friends, reading before
   sleep). He can set a default day and change any day.
4. **Gaming timer** — start a gaming session with a chosen length (e.g. 2
   hours). The phone alarms loudly when time is up and logs how long he
   played. The app cannot control the laptop; the phone is the alarm.
5. **Bedtime lock (firm)** — from bedtime (default 23:00) until morning
   (default 06:00), YouTube is locked on the phone. Opening it shows a
   block screen pointing to his book. Unlocking needs a deliberate step,
   not a single tap (e.g. a 60-second wait plus typing a short sentence),
   and only unlocks for a short time (e.g. 10 minutes). The list of locked
   apps is editable; YouTube is the default.
6. **Night reading mode** — at bedtime the app shows the book he is
   currently reading and lets him log pages or minutes read.
7. **Today's 15** — from the "15-minute routine" video: each day, one
   15-minute thing that is new, a bit uncomfortable, or unexpected (a place
   he has never been, a physical challenge, talking to someone new). The app
   suggests one from a built-in list or he writes his own; he marks it done
   with a short note. A history lets him look back on his interesting days.
8. **My Skills** — things he is learning in life, knowledge or doing
   (a recipe, a language, fixing something, a sport skill). Each skill has
   small ordered steps; he logs practice and sees progress over weeks. A
   step can be used as the day's 15.
9. **Reading** — current book(s), pages/minutes per day.
10. **Simple progress view** — streaks and a weekly look-back (prayers on
    time, gaming hours vs planned, books read, 15s done, skill practice).

## Non-goals

- No iPhone version.
- No control of the laptop (only the phone timer/alarm).
- No accounts, cloud sync, or Play Store release. Installed directly as an
  APK on his phone.
- No social features or sharing.
- No built-in content feed (videos, articles).

## Anti-goals (failure even if it "works")

- The app itself becomes a time sink: no endless lists, feeds, or reasons to
  scroll inside it.
- It nags so much he turns notifications off or uninstalls it.
- The bedtime lock is trivial to bypass with one tap.
- Setup is so heavy he never finishes it. A good default day must work out
  of the box.
- Prayer reminders arrive late or not at all.

## Constraints

- Android only, his personal phone. Sideloaded APK.
- Data stays on the phone (offline-first).
- Locking another app needs Android's Accessibility permission (and
  "display over other apps" for the block screen). He will grant these
  once during setup; the app must explain why clearly.
- Exact alarms for prayer reminders need the exact-alarm permission on
  newer Android versions; battery optimisation may need to be turned off for
  the app.

## Approaches considered

1. **Native Android app (Kotlin + Jetpack Compose)** — can truly lock
   YouTube via an Accessibility Service, reliable exact alarms, offline.
   Most work to build. **Chosen.**
2. Planner app + Android Digital Wellbeing for the lock — simpler, but the
   lock lives outside the app and is easy to switch off. Rejected: firm lock
   is a core requirement.
3. React Native — would still need Android-specific code for locking, so
   double the cost for an iPhone version nobody needs. Rejected.
4. Web app — cannot lock other apps. Rejected.

## Decided "how"

- Native Android: Kotlin, Jetpack Compose.
- Visual design is done first in **Subframe**, then used as the visual
  guide when building the Compose screens.
- Local storage only.

## Ideas borrowed from other apps (picked by Claude, Sayed agreed)

- **Today timeline** looks like Structured: a vertical, colourful timeline;
  each block has an icon, a time and a check circle. Prayers are visually
  distinct anchors on it.
- **Prayer header** from Athan apps and Rhemn: a large "Maghrib in 42 min"
  countdown at the top of Today, with which part of the day he is in.
- **Unlock step** like ScreenZen: wait 60 seconds, then type a sentence.
- **Block screen** like one sec: calm, not angry. Shows the book he is
  reading and a "Read instead" button that opens night reading mode.
- **My Skills** like Duolingo: each skill is a path of steps; finished steps
  fill in, the next step is highlighted.
- **Progress** like Loop: a calendar heat-map per habit (prayers on time,
  reading, 15s, skill practice) plus streak counts.
- **Not taken:** growing pets/trees (Forest, Finch), because they risk becoming
  another thing to stare at.

## Screens (for the Subframe design)

1. Today (timeline around prayers, next prayer countdown, Today's 15 card)
2. Gaming timer (start session, running countdown, time's-up screen)
3. Bedtime lock screen (shown over YouTube) and the unlock step
4. Night reading mode
5. Today's 15 (today's challenge, history)
6. My Skills (list, a skill with its steps and practice log)
7. Progress (streaks, weekly look-back)
8. Settings / first-run setup (location, prayer times, default day,
   bedtime hours, locked apps, permissions)

## Calls made by Claude (Sayed to check)

- **Block timing:** each routine block is anchored either to a clock time
  ("07:00") or to a prayer ("20 min after the first prayer"), chosen per
  block. Prayer-anchored blocks move with prayer times through the year.
- **Day templates:** two templates out of the box, "Study day" and "Free
  day", plus edits to any single day. Each weekday is set to one template.
- **Gaming time's up:** one 15-minute extension allowed per session, logged
  as overtime. After that the stop is final.
- **Unlock limit:** one bedtime unlock per night (10 minutes). After that,
  locked until morning.
- **Turning the lock off:** if the Accessibility service is switched off,
  the app shows a persistent warning and logs it in the weekly look-back.
  No device-admin uninstall blocking: too heavy for a personal app.

## Answers from Sayed

- **Prayers:** three slots: Fajr, Dhuhr with Asr, Maghrib with Isha.
  Times follow the rulings of Sayed Sistani's office (najaf.org, the Imam Ali
  Foundation, London): the Shia Ithna'ashari (Ja'fari) method, with Maghrib
  after the eastern redness has gone, not at sunset. Location: Leeds
  (53.8°N), so a high-latitude rule is needed for summer Fajr/Isha. The
  calculated times must be checked against a Leeds timetable from a
  Sistani-following centre before release, and he can nudge each time by a
  few minutes in settings.
- **Leeds times (decided 2026-12-18):** for Leeds (within 25 km, London time)
  the app uses Sistani's office timetable from najaf.org instead of
  calculating, because no angle reproduces the office's Dawn; everywhere else
  it keeps the calculation. Settings says which source is in use.
- **Lock scope:** he chooses any apps to lock from a list of installed apps
  (YouTube pre-selected). The browser is not blocked.
- **Language:** English and Arabic, switchable in settings. Arabic is fully
  right-to-left. Both are designed in Subframe.
- **Phone:** Samsung Galaxy S22 Ultra (One UI). Setup must walk him through
  Samsung's battery settings (put the app in "Never sleeping apps") so
  prayer reminders and the lock aren't killed in the background.

## Left to the builder

- Libraries (e.g. Room for storage, an Adhan prayer-time library,
  AlarmManager/WorkManager), architecture, and build setup.
- Exact unlock friction mechanics, within "deliberate, not one tap".
- Built-in list of Today's 15 ideas (start with ~50 across the three types).
- Visual style, to be explored in Subframe with Sayed.
- How the APK reaches his phone (e.g. a GitHub Actions build he downloads).
