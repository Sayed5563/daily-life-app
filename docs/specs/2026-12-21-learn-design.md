# Project 3 — Learn tab (daily lessons, quizzes, paths)

Approved by Sayed on 2026-12-21 in conversation ("all of it", "go", "ok" on the
mockups). Mockups on Subframe canvas "App screens" (project 4c532a5918d4):
"Learn · Home" (3a94e850-b05b-410e-a339-4c709aca67ec), "Learn · Lesson"
(a8059328-ebed-4cab-b59d-06db16483992), "Learn · Quiz"
(33940577-0dc1-42be-bceb-f755f8f084cf), "Learn · Path"
(a5d6e631-5616-460a-a3aa-a5ecf594dcd5). Read their code with the Subframe tools for
exact values; this doc is the binding summary. They use the New look A system
(docs/specs/2026-12-19-new-look-a-design.md), already built.

## Why

The app exists to stop Sayed (a university student in Leeds) losing time to games,
YouTube and Shorts. He asked for "learning new skill and new facts and information
it deserves to learn". The Learn tab gives him a short, worthwhile thing to do in
the moments he would otherwise scroll: one lesson of 3–5 minutes a day, a quick quiz,
and paths that build up over days. It is used by his friends and family too.

This is project 3 of 4 (then: "make it mine" onboarding).

## Goals

- A **Learn tab** (4th tab) with today's lesson, a quick review, your paths and
  more paths.
- **Lessons**: 3–5 minutes, a few short cards, plain words, real examples.
- **Quiz**: 3 questions after every lesson; a wrong answer shows why.
- **Paths**: each topic is an ordered path of 10 lessons; finish all 10 for a badge.
- **Review**: questions you got wrong come back later so you remember them.
- **Streak**: days in a row you learned something.
- **Content online**, same way as programmes: built-in starter set, updates and new
  paths from the public library without an app update.

## Non-goals / anti-goals

- No religious content in lessons (Sayed: "does not make Islamic content").
- Nothing personal leaves the phone. No accounts, no scores uploaded.
- No reminders or notifications for Learn (it is something to reach for, not a nag).
- Not a course platform: no video, no audio, no free-text answers, no AI.
- Must not punish: a broken streak only resets the number; nothing is lost or locked.
- Must not be wrong: facts and numbers must be correct and current for the UK.

## Decided with Sayed

- **Topics — all six** (one path each): Money basics; Body and health; How things
  work; Study smarter; History and world; Life skills.
- My proposal accepted with "go": today's lesson, 3-question quiz with "why",
  paths of 10 lessons with a badge, streak, review of missed questions, Learn tab
  between Grow and Me, works offline, English and Arabic.

## Screens (see mockups)

### Bottom bar
Four tabs: Today, Grow, **Learn**, Me. Learn icon from the Feather set (book-open);
route `learn`. Learn's area colour is `Area.CYAN` (strong/tint).

### Learn home (route `learn`)
- Title "Learn", line "Five minutes. Something worth knowing.", streak pill on the
  right ("🔥 6"; hidden when the streak is 0).
- **Today's lesson** hero card (HeroCard in Area.CYAN): "Today's lesson · <Path>",
  minutes chip, lesson title, one-line summary, "Lesson N of 10 · then 3 questions",
  white "Start" pill. When today's lesson is already done: "Done for today" state with
  the score and "Next lesson tomorrow" (and a secondary "Read again").
  When every path is finished: "All paths done" state.
- **Quick review** row (shown only when review questions are due): "Quick review",
  "<n> questions you missed before · 1 min", "Go".
- **Your paths**: one row per started, unfinished path: icon circle in the path's
  area tint, title, progress bar, "k/10".
- **More paths**: 2-column grid of paths not started yet (icon, title, "10 lessons").
  Finished paths appear in a "Finished" row group at the bottom with a ✓ badge.

### Lesson (route `learn/lesson/{pathId}/{lessonId}`)
- Close ✕ and a segmented progress bar (one segment per card), "<Path> · Lesson N".
- One card at a time in a big white card: title, paragraphs, optional "IN NUMBERS"
  box (rows of label → value, in the path's tint), optional "TIP" box.
- Back / Next buttons; swipe left/right also moves. Last card's button: "Start quiz".
- Closing mid-lesson asks nothing and saves nothing (it is 4 minutes).

### Quiz (route `learn/quiz/{pathId}/{lessonId}`, also used for review)
- Close ✕, a 3-segment bar (green right / red wrong / grey to come), "Question k of 3",
  the question.
- 3 answer options (2–4 allowed by the format). Tap one: it locks. The picked wrong
  answer goes red with "Your answer"; the right one goes green with "✓ Right"; the
  rest go grey. A "WHY" card explains. "Next question" / last one: "See result".
- Result: "<k> of 3 right", a short line, the path progress and when the next
  lesson opens ("Next lesson tomorrow"), one button "Back to Learn".

### Path (route `learn/path/{pathId}`)
- Coloured header (path's area): "‹ Learn", "Path · 10 lessons", title, description,
  progress bar "k of 10".
- 10 rows: done (✓ circle, "k of 3 right", tap to read again), current (highlighted,
  "Today · 4 min", Start), locked (grey, 🔒, title visible).
- Footer: "One new lesson a day. Finish all 10 to earn the badge."

### Today tab
- One small card in Today's list (below programmes, above Up next): "Today's lesson"
  + title + "4 min", tap opens the lesson. Hidden when done for today or nothing left.

### Me tab
- Finished paths add a medal to the existing Badges card (the same card programmes
  use), named after the path ("Money basics").

## Rules

- **Day** uses the same 04:00 cutoff as programmes (`ProgrammeRules.programmeDate`).
- **Unlocking.** In each path, lesson 1 is open. Lesson n+1 unlocks on the day *after*
  lesson n was finished (finished = quiz completed, any score). So at most one new
  lesson per path per day. Done lessons can always be read again (no quiz score
  change).
- **Today's lesson** = the next open, unfinished lesson in the path used most
  recently (last lesson finished); if none started, lesson 1 of the first path in
  topic order. If that path's next lesson is locked until tomorrow, today's lesson
  is "done for today" (the user can still start another path from More paths —
  starting a new path is allowed any day).
- **Score.** Each finished lesson stores the best score (0–3) and the date first
  finished. Reading again later does not change it.
- **Review (spaced).** A question answered wrong goes into review, due the next
  day. In review: right → next due after 3 days, then 7, then it leaves review;
  wrong → due again next day (back to step 1). Quick review shows up to 5 due
  questions, oldest due first. Review questions are shown with the same Quiz screen.
- **Streak.** A day counts if at least one lesson was finished or one review was
  completed that day. Streak = consecutive counted days ending today, or ending
  yesterday if today is not counted yet. Shown on Learn home only.
- **Badge.** A path is finished when all its lessons are finished. One medal per
  finished path, shown in Me's Badges card.
- **Content changes.** Progress is stored by path id and lesson id. If a path's new
  version removes a lesson, its progress is ignored; new lessons appear in order. A
  review item whose question id no longer exists is dropped silently.

## Content

- Same public library as programmes:
  `https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/`
  New: `learn/index.json` (`{ "schema": 1, "paths": [ { "id", "version", "file" } ] }`)
  and `learn/paths/<id>.json`. Bundled copy in the APK; fetched with the same rules
  as programmes (at most every 24 h, safe paths only, bounded read, validate, keep
  last good copy, nothing personal sent).
- Path JSON: id, version, topic (money|body|how|study|history|life), area key,
  icon key, title/description in en+ar, lessons[] in order. Lesson: id, minutes,
  title/summary en+ar, cards[] (2–6) each with optional title, paragraphs[] (en+ar),
  optional numbers[] (label+value en+ar), optional tip (en+ar); quiz[] of exactly 3
  questions: id, question (en+ar), options[] 2–4 (en+ar), correct index, why (en+ar).
- Validation rejects a path missing any English or Arabic text, with a lesson count
  other than 10, duplicate ids, or a correct index out of range.
- **Starter set: 6 paths × 10 lessons = 60 lessons, 180 questions**, written in
  plain British English with natural Arabic. UK context (pounds, NHS, UK law) where
  it matters. Each lesson: one clear idea, a real example, one number or fact that
  sticks. No medical advice beyond common, well-established guidance; money lessons
  are general education, not advice. Facts must be checkable; dates and figures
  current as of 2026.
  - Money basics: where money goes; 50/30/20 budget; interest on interest; good
    debt/bad debt; credit scores; student loans (UK Plan 5 basics); spotting scams;
    payslips and tax (UK); saving for emergencies; buying smart.
  - Body and health: sleep; caffeine; water; walking and the heart; muscles and
    protein; sugar and energy; screens and eyes; posture; stress; how habits form.
  - How things work: the internet; Wi-Fi; phones and batteries; GPS; electricity at
    home; engines and electric cars; planes; fridges; search engines; how apps make
    money.
  - Study smarter: active recall; spacing; the forgetting curve; focus and phones;
    Pomodoro; note-taking; sleep and memory; exam nerves; reading faster; teaching to
    learn.
  - History and world: the printing press; the Industrial Revolution (and Leeds);
    the world wars in brief; the NHS; the internet's history; the Moon landing;
    Brexit in brief (facts only); world population; climate basics; big inventions.
  - Life skills: cooking 5 basic meals; food safety; cleaning a room fast; laundry;
    basic first aid (when to call 999/111); fixing a blocked sink; renting (deposits,
    contracts); bills (council tax, energy); talking on the phone with confidence;
    time planning a week.
- No religious content anywhere in lesson text.

## Data

- Room v2 → v3 migration, additive only:
  - `learn_lessons` (pathId, lessonId, firstDoneDate, bestScore, lastDoneDate),
    PK (pathId, lessonId).
  - `learn_reviews` (questionId PK, pathId, lessonId, dueDate, step).
  - `learn_days` (date PK) — days that count for the streak.
  - `learn_paths_done` (pathId PK, date) — finished paths (badges).
- Existing data untouched; migration test like `MigrationTest`.

## Calls I made (Sayed can override)

- Learn's colour is `Area.CYAN`. Each path has its own area from the content's area
  key: money → CYAN, body → GROW, how → SLATE, study → FOCUS, history → AMBER,
  life → READING; unknown key → CYAN.
- One new lesson per path per day, but several paths may move on the same day.
- No reminder for Learn.
- Quiz options are shuffled each time (correct index tracked by content order).
- Arabic digits follow the app's current behaviour (same as programmes).
- Today card is small and hides once today's lesson is done.

## Builder questions settled (my calls)

- **Several paths in progress.** The hero shows the open lesson of the most
  recently used path; if that one is done for today, it shows the open lesson of
  another started path (oldest started first); only when none is open does it say
  "Done for today". Every "Your paths" row with an open lesson has a Start button.
- **Clock.** Store dates only (04:00 programme date). Trust the device clock. A
  lesson unlocks when today's date is after the previous lesson's first-done date,
  so a clock moved backwards only keeps things locked; nothing breaks.
- **Read again** shows the cards only, no quiz; it changes nothing.
- **Into review** only from the first quiz of a lesson (wrong answers then). The
  due dates count from that day's programme date: +1 day, then +3, then +7, then out.
- **Lesson quiz is all-or-nothing**: saved when "See result" shows. Closing earlier
  saves nothing and the lesson stays open.
- **Review answers save one by one.** Answering at least one review question counts
  the day for the streak.
- **Badges stay.** Finishing a path is recorded in `learn_paths_done` (pathId PK,
  date) so a later content change can never take a badge back.
- **Content updates.** Lesson and question ids are stable by rule (the content
  author never reuses or renames them). A path that fails validation is dropped on
  its own (the last good copy stays; other paths still load). Unknown topic → listed
  after the known ones; unknown icon → `book`; unknown area → CYAN.
- **Arabic.** Everything mirrors with the layout (bar, Back/Next, swipe direction).
- **Shuffle** is fixed per quiz (seeded by lesson id + date) and kept across rotation.
- **Doc vs mockup.** This doc wins where they differ; the streak pill is hidden at 0.
- **Backup.** The app has `allowBackup="false"` and no export, so the new tables stay
  on the phone like everything else.

## Left to the builder

- Exact card layout values from the mockups; animations follow existing motion
  tokens.
- Icon keys for paths: `coin`, `heart`, `cog`, `brain`, `globe`, `chef`; unknown key
  falls back to `book`.
