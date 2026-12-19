# Programmes Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Multi-day programmes (levels, daily task/why/tip, honest calendar, notes/photos, badges, reminders) with content from a public online library plus a bundled starter set of 8.

**Architecture:** Pure rules (day numbering, progress, badge, limits, task text) live in `core` as plain Kotlin and are unit-tested with JUnit 5. The app module parses and validates the JSON content (kotlinx.serialization, already used), stores runs in Room (schema v2 with a real migration), downloads the library with the platform HTTP client, and draws the new screens with the New look A components.

**Tech Stack:** Kotlin 2.0.21, Compose (BOM 2024.12.01), Room 2.6.1, kotlinx-serialization-json 1.7.3, navigation-compose 2.8.5, Robolectric `@Config(sdk=[34])`, JUnit 5 in core.

**Spec:** `docs/specs/2026-12-19-programmes-design.md` (binding, including its "Calls made" section). Mockups: Subframe project `4c532a5918d4`, pages Grow `daddac6e-274d-4d68-87e6-50d3ae6c0eb2`, Programme page `495f5c13-5027-4537-a6fb-c14a551cb733`, Start `601a431a-a935-4487-a269-605b51956370`, Finished `36365c33-c6fa-4905-aea2-a139145220b8`. Visual system: `docs/specs/2026-12-19-new-look-a-design.md` (already built: `ui/theme`, `ui/components`).

## Global Constraints

- No religious content in programmes or ideas; remove challenge ideas `dua` and `memorise-verse`.
- Nothing personal leaves the phone; the only network call is GET of the public library.
- Library base URL: `https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/` (`index.json`, `programmes/<id>.json`). Bundled copy in `app/src/main/assets/content/` with the same layout.
- Content `schema` = 1. Programme `days` ∈ {7, 14, 30}. Topics, fixed order: sleep, screens, body, mind, skills, people.
- Programme day = 04:00 to 03:59 next morning, local time. Day 1 = start date. Only the current programme day can be ticked/un-ticked; no back-filling.
- Badge needed = ceil(0.8 × D): 7 → 6, 14 → 12, 30 → 24.
- At most 3 active runs; the same programme can't be active twice; a finished/stopped one can be started again.
- Start choice: "Today"/"Tomorrow"; default Today before 18:00, Tomorrow from 18:00, except `nightly: true` programmes which default to Today.
- A run stores a snapshot of the programme JSON at start; library updates never change a started run.
- Photos: Android photo picker (no storage permission), downscaled JPEG, long edge ≤ 1600 px, stored in app private files; never uploaded.
- Fetch at most once per 24 h, on app to-front, only when online; failed or invalid downloads are silent and keep the old copy; unknown `schema` ignores the whole download.
- New permission: INTERNET only. No new runtime libraries (test-only `androidx.room:room-testing` at the Room version is allowed).
- Room schema v1 → v2 with an explicit `Migration(1, 2)`; no destructive fallback; export schema `2.json`.
- New look A tokens/components only; no colour literals outside `ui/theme` (NoHardCodedColoursTest). Night screens untouched.
- English and Arabic for all strings and content; RTL correct (dot strip and calendar mirror).
- Commits end with the session trailer. Full check before each task's final commit: `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`.

## Review Focus

- A run whose start was "Tomorrow": before it begins, Today/Grow show "Starts tomorrow", not "Day 0" or a negative day, and Done is not offered.
- The app not opened for days: on the next open, missed days show as missed, the day number is right, and a run past its last day becomes finished exactly once (Finished screen once).
- Done tapped at 00:30 counts for the previous programme day (04:00 cutoff), including on the last day of a run.
- A downloaded file with missing Arabic text, wrong day count or bad JSON is ignored and the bundled/cached copy still shows; the library never ends up empty.
- Upgrading from v0.3.0 (schema v1 with real data): all existing prayers, limits, reading, challenges, skills survive the migration.

---

### Task 1: Core programme rules

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/programme/Programme.kt` (model), `core/src/main/kotlin/app/dailylife/core/programme/ProgrammeRules.kt` (rules)
- Test: `core/src/test/kotlin/app/dailylife/core/programme/ProgrammeRulesTest.kt`

**Interfaces:**
- Produces:
  - `enum class Topic { SLEEP, SCREENS, BODY, MIND, SKILLS, PEOPLE }`; `enum class Level { EASY, MEDIUM, HARD }`
  - `data class Text(val en: String, val ar: String) { fun of(arabic: Boolean): String }`
  - `data class DayText(val task: Text?, val why: Text?, val tip: Text?)`
  - `data class ProgrammeDay(val task: Text, val why: Text, val tip: Text, val levels: Map<Level, DayText> = emptyMap())`
  - `data class LevelDef(val target: Text)`
  - `data class Programme(val id: String, val version: Int, val topic: Topic?, val area: String?, val icon: String?, val days: Int, val nightly: Boolean, val reminder: LocalTime?, val title: Text, val why: Text, val badgeName: Text, val levels: Map<Level, LevelDef>, val dayList: List<ProgrammeDay>)` (topic null = unknown topic)
  - `object ProgrammeRules` with:
    - `const val DAY_CUTOFF_HOUR = 4`
    - `fun programmeDate(now: ZonedDateTime): LocalDate` (date of `now.minusHours(4)`)
    - `fun dayNumber(start: LocalDate, today: LocalDate): Int` (1-based; ≤ 0 before start)
    - `fun badgeNeeded(days: Int): Int` = ceil(0.8 × days)
    - `data class Progress(val day: Int, val days: Int, val done: Int, val missed: Int, val todayDone: Boolean, val notStarted: Boolean, val over: Boolean, val earned: Boolean)`
    - `fun progress(days: Int, start: LocalDate, doneDays: Set<Int>, today: LocalDate): Progress` — missed = past days (1 until min(day, days+1)) not in doneDays; `over` = day > days; `earned` = over && done ≥ badgeNeeded
    - `fun canStart(programmeId: String, activeIds: List<String>): StartCheck` where `enum class StartCheck { OK, LIMIT_REACHED, ALREADY_ACTIVE }`; `const val MAX_ACTIVE = 3`
    - `fun defaultStartsToday(now: ZonedDateTime, nightly: Boolean): Boolean` (true if nightly or hour < 18)
    - `fun task(p: Programme, level: Level, day: Int): Triple<Text, Text, Text>` — task/why/tip for day (1-based), level override fields win, `{target}` replaced in both languages by the level's target; day clamped to 1..days
    - `fun nextLevel(level: Level): Level?`

- [ ] **Step 1: Write failing tests** in `ProgrammeRulesTest` (JUnit 5):
  - `cutoffAt4am`: 2026-12-20T00:30 → 2026-12-19; 03:59 → 19th; 04:00 → 20th.
  - `dayNumbers`: start 12-19, today 12-19 → 1; 12-23 → 5; 12-18 → 0.
  - `badgeThresholds`: 7→6, 14→12, 30→24.
  - `progressHonestCalendar`: days 14, start 12-15, today 12-19 (day 5), done {1,2,4} → done 3, missed 1, todayDone false, over false.
  - `progressNotStarted`: start tomorrow → notStarted true, day 0, missed 0.
  - `progressOverAndEarned`: days 14, today = start+14, done 12 days → over true, earned true; done 11 → earned false.
  - `limitAndDuplicate`: 3 active → LIMIT_REACHED; id already active → ALREADY_ACTIVE (checked first); else OK.
  - `startDefault`: 17:59 → today; 18:00 → tomorrow; 23:00 nightly → today.
  - `taskTextWithTargetAndOverride`: "Read {target} pages" with MEDIUM target "10" → "Read 10 pages" (en and ar); a HARD override task replaces only the task, why/tip fall back.
- [ ] **Step 2:** `./gradlew :core:test --tests '*ProgrammeRulesTest'` — fails to compile.
- [ ] **Step 3:** Implement the model and rules.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: core rules`.

---

### Task 2: Content parsing, validation and the starter set

**Files:**
- Create: `app/src/main/java/app/dailylife/programme/ContentJson.kt` (DTOs + parse + validate + merge)
- Create: `app/src/main/assets/content/index.json`, `app/src/main/assets/content/programmes/<id>.json` × 8
- Modify: `core/src/main/kotlin/app/dailylife/core/grow/Challenges.kt` (remove `dua`, `memorise-verse`)
- Test: `app/src/test/java/app/dailylife/programme/ContentJsonTest.kt`, `app/src/test/java/app/dailylife/programme/StarterSetTest.kt`, existing core Challenges tests updated if they count ideas

**Interfaces:**
- Consumes: Task 1 model.
- Produces:
  - `const val CONTENT_SCHEMA = 1`
  - `data class IndexEntry(val id: String, val version: Int, val file: String)`
  - `object ContentJson { fun parseIndex(json: String): List<IndexEntry>?` (null if bad JSON or schema ≠ 1) `; fun parseProgramme(json: String): Programme?` (null if invalid) `; fun merge(vararg sources: List<Programme>): List<Programme>` (newest version per id wins; stable order: topic order then title en) `}`
  - JSON shape (exact keys): `{"schema":1,"programmes":[{"id","version","file"}]}`; programme: `id, version, topic, area, icon, days, nightly, reminder ("HH:mm" or absent), title{en,ar}, why{en,ar}, badgeName{en,ar}, levels{easy{target{en,ar}},medium{…},hard{…}}, dayList:[{task{en,ar},why{en,ar},tip{en,ar},levels?{easy?{task?,why?,tip?},…}}]`.
  - Validation rejects: missing/blank en or ar in any text, `days` ∉ {7,14,30}, `dayList.size != days`, missing any of the 3 levels, blank id. Unknown topic/area/icon is accepted (topic → null).
  - Starter ids: `wake-early`, `no-shorts-in-bed` (nightly), `gaming-in-slot`, `read-daily`, `get-fit`, `water-and-sleep` (nightly), `type-faster`, `call-family`.

- [ ] **Step 1: Failing tests**
  - `ContentJsonTest`: `parsesValidProgramme`; `rejectsMissingArabic`; `rejectsWrongDayCount`; `rejectsBadDays` (days 10); `rejectsMissingLevel`; `badJsonIsNull`; `unknownSchemaIndexIsNull`; `unknownTopicKept` (topic null); `mergeNewestVersionWins`.
  - `StarterSetTest` (Robolectric, reads real assets): `indexListsEightProgrammes`; `everyBundledProgrammeValidates`; `idsMatchTheSpec` (the 8 ids above); `noReligiousWords` (no "dua", "Qur", "ayah", "salah", "mosque", "دعاء", "قرآن", "آية" in any text, case-insensitive); `everyDayIsDifferent` (within a programme, no two days share the same English task).
  - Core: a test that `Challenges` has no idea with id `dua` or `memorise-verse`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*ContentJsonTest' --tests '*StarterSetTest'` and `:core:test` — fail.
- [ ] **Step 3:** Implement `ContentJson`; write the 8 programmes in English and simple Modern Standard Arabic: realistic, progressive, specific day by day; three level targets each; default reminder times: 22:30 for nightly programmes, 21:00 (an evening check-in) for the others; badge names; icon keys from: `sun, phone-off, gamepad, book, run, water, keyboard, phone-call`. Remove the two ideas.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: content format and starter set`.

---

### Task 3: Storage (Room v2) and repository

**Files:**
- Modify: `app/src/main/java/app/dailylife/data/Entities.kt`, `Daos.kt`, `AppDatabase.kt` (version 2, migration), `AppContainer.kt` (`.addMigrations(MIGRATION_1_2)`, `programmes` repo)
- Create: `app/src/main/java/app/dailylife/data/Migrations.kt`, `app/src/main/java/app/dailylife/programme/ProgrammeRepository.kt`
- Create: `app/schemas/app.dailylife.data.AppDatabase/2.json` (generated by the build)
- Modify: `app/build.gradle.kts` (`testImplementation` room-testing; Room schema dir as assets for tests if needed)
- Test: `app/src/test/java/app/dailylife/data/MigrationTest.kt`, `app/src/test/java/app/dailylife/programme/ProgrammeRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 rules; Task 2 `ContentJson.parseProgramme` (to read snapshots).
- Produces:
  - `ProgrammeRunEntity(id: String PK, programmeId, level: String, startDate: LocalDate-as-epochDay Long, reminderMinutes: Int?, state: String (ACTIVE|FINISHED|STOPPED), stoppedDay: Int?, finishSeen: Boolean, snapshotJson: String, createdAt: Long)`
  - `ProgrammeDayEntity(runId, day: Int, date: Long epochDay, done: Boolean, note: String?, photo: String?)` PK (runId, day)
  - `val MIGRATION_1_2: Migration` creating exactly those two tables (and an index on runId).
  - `data class Run(val id: String, val programme: Programme, val level: Level, val start: LocalDate, val reminder: LocalTime?, val state: RunState, val stoppedDay: Int?, val finishSeen: Boolean, val days: Map<Int, RunDay>)`; `data class RunDay(val day: Int, val date: LocalDate, val done: Boolean, val note: String?, val photo: String?)`; `enum class RunState { ACTIVE, FINISHED, STOPPED }`
  - `class ProgrammeRepository(db: AppDatabase, clock: Clock, newId: () -> String)`:
    - `fun runs(): Flow<List<Run>>` (all, newest first); `fun active(): Flow<List<Run>>`
    - `suspend fun start(p: Programme, level: Level, startsToday: Boolean, reminder: LocalTime?): Result<Run>` — fails with `StartCheck` reason via `ProgrammeRules.canStart`; stores snapshot JSON
    - `suspend fun setDone(runId: String, done: Boolean)` — only for the current programme day (`ProgrammeRules.programmeDate(now)`); no-op otherwise
    - `suspend fun saveNote(runId: String, note: String?, photo: String?)` — current day only
    - `suspend fun stop(runId: String)` — state STOPPED, stoppedDay = current day number
    - `suspend fun finishDue(): List<Run>` — marks ACTIVE runs past their last day FINISHED; returns those newly finished
    - `suspend fun markFinishSeen(runId: String)`; `suspend fun setReminder(runId: String, time: LocalTime?)`
- [ ] **Step 1: Failing tests**
  - `MigrationTest` (Robolectric + room-testing `MigrationTestHelper`, schemas from `app/schemas`): create v1, insert a prayer mark, a skill and a challenge; migrate to 2 with `MIGRATION_1_2`; rows still there; new tables exist and accept a row.
  - `ProgrammeRepositoryTest` (in-memory Room, fixed `Clock`): `startTodayIsDayOne`; `startTomorrowIsNotStarted`; `fourthActiveIsRefused`; `sameProgrammeTwiceRefused`; `doneAt0030CountsForPreviousDay`; `cannotTickPastDay` (move clock a day, setDone for old day does nothing); `stopRecordsDay`; `finishDueFinishesOnce` (second call returns empty); `snapshotSurvivesLibraryChange` (run keeps old title after a newer programme version exists).
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement entities, DAO, migration, repository; bump DB version to 2.
- [ ] **Step 4:** Run — PASS; full check (schema `2.json` generated and committed).
- [ ] **Step 5:** Commit `Programmes: storage and repository`.

---

### Task 4: Library store and online fetch

**Files:**
- Create: `app/src/main/java/app/dailylife/programme/LibraryStore.kt`, `app/src/main/java/app/dailylife/programme/LibraryFetcher.kt`
- Modify: `app/src/main/AndroidManifest.xml` (INTERNET), `AppContainer.kt` (`programmeLibrary`), `MainActivity.kt` or the existing to-front hook (call `refreshIfDue()` off the main thread)
- Modify: `data/SettingsStore.kt` (last fetch time) — or a small private prefs file in LibraryStore
- Test: `app/src/test/java/app/dailylife/programme/LibraryStoreTest.kt`

**Interfaces:**
- Consumes: Task 2 `ContentJson`.
- Produces:
  - `class LibraryStore(context: Context, fetch: suspend (url: String) -> String?, clock: Clock)`:
    - `val programmes: StateFlow<List<Programme>>` — bundled (assets) ∪ cached (`filesDir/content/`), merged by `ContentJson.merge`
    - `suspend fun refreshIfDue(): Boolean` — skips if last success < 24 h ago; fetches `index.json`, then each entry whose version > known; validates; writes valid files atomically (temp + rename); updates last-fetch time only on a successful index read; returns true if anything changed
    - `fun programme(id: String): Programme?`
  - `object LibraryFetcher { const val BASE = "https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/"; suspend fun get(url: String): String? }` — `HttpURLConnection`, 10 s timeouts, null on any failure or non-200, runs on `Dispatchers.IO`.
- [ ] **Step 1: Failing tests** (`LibraryStoreTest`, Robolectric, fake `fetch` map):
  - `bundledShownWithoutNetwork` (fetch returns null → 8 programmes).
  - `newerVersionReplacesBundled`; `newProgrammeAdded` (9 programmes).
  - `invalidDownloadIgnored` (bad JSON / missing Arabic → bundled copy stays).
  - `unknownSchemaIgnored`.
  - `notFetchedTwiceIn24h` (count fetch calls); `fetchedAgainAfter24h`.
  - `cachedSurvivesRestart` (new LibraryStore on same files dir sees the downloaded one).
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement; add INTERNET permission; wire `refreshIfDue()` on to-front.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: online library with offline cache`.

---

### Task 5: Grow programmes section and Start page

**Files:**
- Create: `app/src/main/java/app/dailylife/programme/ProgrammesViewModel.kt`, `programme/StartScreen.kt`, `programme/ProgrammeCards.kt` (hero card, row, dot strip, library row, topic pills)
- Modify: `grow/GrowScreen.kt` (sections: My programmes, Start a programme, My skills, quick idea line, past challenges), `ui/nav/AppNav.kt` (routes `grow/programme/start/{id}`), `ui/theme/Areas.kt` (programme icon/area mapping), `ui/nav/Icons.kt` (any missing icons), strings EN+AR
- Test: `app/src/test/java/app/dailylife/programme/StartScreenTest.kt`, `app/src/test/java/app/dailylife/grow/GrowProgrammesTest.kt`

**Interfaces:**
- Consumes: Tasks 1–4 (`ProgrammeRepository`, `LibraryStore`, `ProgrammeRules`).
- Produces:
  - `Routes.PROGRAMME_START = "grow/programme/start/{id}"`, `Routes.PROGRAMME = "grow/programme/{runId}"` (screen in Task 6), `Routes.PROGRAMME_FINISHED = "grow/programme/finished/{runId}"` (Task 6)
  - `class ProgrammesViewModel(repo: ProgrammeRepository, library: LibraryStore, clock: Clock)`: `val ui: StateFlow<ProgrammesUi>` with `active: List<ActiveCard>`, `library: List<Programme>`, `topics: List<Topic>`; `fun start(id: String, level: Level, today: Boolean, reminder: LocalTime?): StartCheck`; `fun setDone(runId: String, done: Boolean)`
  - `fun Programme.areaOf(): Area` and `fun Programme.iconOf(): ImageVector` in `ui/theme/Areas.kt` (unknown → topic default; null topic → SLATE)
  - Tags: `programmes_active`, `programme_card_<runId>`, `programme_dots_<runId>`, `library_row_<id>`, `topic_<TOPIC>`, `start_level_<LEVEL>`, `start_today`, `start_tomorrow`, `start_reminder`, `start_go`, `start_blocked`
- Layout per spec "Grow" and "Start a programme" and the mockups; quick idea line opens the existing challenge flow.
- [ ] **Step 1: Failing tests**
  - `StartScreenTest`: `threeLevelsWithTargets`; `defaultLevelIsMedium`; `startCreatesRunAndReturns`; `blockedWhenThreeActive` (`start_blocked` shown, `start_go` disabled); `tomorrowDefaultAfter6pm`.
  - `GrowProgrammesTest`: `activeShowsHeroAndRows`; `dotStripShowsDoneMissedToday` (semantics/tag per dot state); `topicFilterNarrowsLibrary`; `startsTomorrowCardSaysSo`; `arabicGrowMirrors`.
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: Grow section and Start page`.

---

### Task 6: Programme page, note/photo, Finished screen

**Files:**
- Create: `programme/ProgrammeScreen.kt`, `programme/NoteSheet.kt`, `programme/FinishedScreen.kt`, `programme/PhotoStore.kt`, `programme/ProgrammeViewModel.kt`
- Modify: `ui/nav/AppNav.kt` (routes from Task 5), strings EN+AR
- Test: `app/src/test/java/app/dailylife/programme/ProgrammeScreenTest.kt`, `app/src/test/java/app/dailylife/programme/PhotoStoreTest.kt`

**Interfaces:**
- Consumes: Tasks 1, 3, 5.
- Produces:
  - `class PhotoStore(filesDir: File) { suspend fun save(input: InputStream): String?` (downscale to long edge ≤ 1600, JPEG q85, returns file name) `; fun file(name: String): File; fun delete(name: String) }`
  - Photo picking via `ActivityResultContracts.PickVisualMedia(ImageOnly)`.
  - Tags: `programme_done`, `programme_note`, `calendar_day_<n>` (with state in a semantics property: DONE/MISSED/TODAY/FUTURE), `note_row_<n>`, `programme_stop`, `finished_badge`, `finished_next_level`.
- Layout per spec "Programme page" and "Finished" and the mockups. Done → note sheet (text + "Add photo" + Skip); after Done, "Done ✓" with Undo; past day tap shows that day's note read-only. Stop asks to confirm. Finished screen shown once for a newly finished run (`finishSeen`), and from history.
- [ ] **Step 1: Failing tests**
  - `ProgrammeScreenTest`: `doneMarksTodayAndShowsUndo`; `noteSavedForToday`; `calendarStatesMatchProgress` (done/missed/today/future); `stopConfirmsAndEnds`; `finishedShowsBadgeWhenEarned` and `finishedWithoutBadgeIsCalm`; `tryNextLevelStartsNewRun`.
  - `PhotoStoreTest`: `downscalesLongEdgeTo1600` (3200×1000 → 1600×500); `deleteRemovesFile`.
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: programme page, notes and photos, finish`.

---

### Task 7: Reminders

**Files:**
- Modify: `alarm/AlarmScheduler.kt` (programme reminders in `rescheduleAll`), `alarm/AlarmReceiver.kt` (new kind), `alarm/Notifications.kt` (channel `programme`, ids 150–152), `programme/ProgrammeRepository.kt` callers (reschedule after start/stop/setReminder/finish)
- Create: `core/src/main/kotlin/app/dailylife/core/programme/ReminderPlanner.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/programme/ReminderPlannerTest.kt`, `app/src/test/java/app/dailylife/alarm/ProgrammeReminderTest.kt`

**Interfaces:**
- Produces: `object ReminderPlanner { data class Planned(val runId: String, val requestCode: Int, val at: ZonedDateTime); fun plan(runs: List<ReminderInput>, now: ZonedDateTime): List<Planned> }` with `data class ReminderInput(val runId: String, val start: LocalDate, val days: Int, val time: LocalTime?, val todayDone: Boolean)`; request codes 201, 202, 203 by position of active runs sorted by createdAt; next occurrence of `time` that is within the run's days; skipped for runs with no time; `AlarmScheduler.KIND_PROGRAMME = "programme"`.
- Receiver: re-reads the run; notifies only if ACTIVE and today's programme day not done; tap opens `grow/programme/{runId}` (reuse the app's existing RouteRequest mechanism).
- [ ] **Step 1: Failing tests**
  - `ReminderPlannerTest`: `nextOccurrenceToday`; `afterTimeGoesTomorrow`; `noTimeNoAlarm`; `notAfterLastDay`; `codesByOrder`.
  - `ProgrammeReminderTest` (Robolectric): `notifiesWhenNotDone`; `silentWhenDone`; `silentWhenStopped`.
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Programmes: reminders`.

---

### Task 8: Today cards, Me badges and history

**Files:**
- Modify: `today/TodayScreen.kt` (programme cards between the challenge card and Up next), `today/TodayViewModel.kt` or reuse `ProgrammesViewModel` (consistent with how AppNav provides view models), `me/MeScreen.kt` (Badges card + "All programmes" link), `ui/nav/AppNav.kt` (`Routes.PROGRAMME_HISTORY = "me/programmes"`), strings EN+AR, `MainActivity`/to-front hook (call `finishDue()` and open the Finished screen once for a newly finished run)
- Create: `programme/HistoryScreen.kt`
- Test: `app/src/test/java/app/dailylife/today/TodayProgrammesTest.kt`, `app/src/test/java/app/dailylife/me/BadgesTest.kt`

**Interfaces:**
- Consumes: Tasks 3, 5, 6.
- Tags: `today_programme_<runId>`, `today_programme_done_<runId>`, `badges`, `badge_<runId>`, `badges_empty`, `history_row_<runId>`.
- [ ] **Step 1: Failing tests**
  - `TodayProgrammesTest`: `cardPerActiveRun` (2 runs → 2 cards); `doneFromTodayMarksRun`; `notStartedCardSaysStartsTomorrow` (no done circle); `noRunsNoCards`.
  - `BadgesTest`: `earnedRunShowsMedal` (name, level, date); `unearnedFinishedHasNoMedal`; `emptyState`; `historyListsFinishedAndStopped` ("stopped on day N").
  - A to-front test: a run past its end opens the Finished screen once, not on the next open.
- [ ] **Step 2:** Run — fail.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run — PASS; full check plus `:app:assembleRelease`.
- [ ] **Step 5:** Commit `Programmes: Today cards, badges and history`.

---

### After all tasks (controller, not a subagent task)

Publish the library: nothing to copy. The app repo is public, and the library is served straight from `app/src/main/assets/content/` on `main`, so merging this branch to `main` publishes it. Check after merge that `https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/index.json` returns 200.
