# Learn Tab Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A fourth "Learn" tab with a daily 3–5 minute lesson, a 3-question quiz with "why", paths of 10 lessons with a badge, spaced review of missed questions and a streak, with content bundled and updated from the public library.

**Architecture:** Pure rules (unlock, today's lesson, review steps, streak, shuffle) live in `core/learn` with JUnit 5 tests. The app gets a Learn content parser, a library store that reuses the programmes store logic, four new Room tables (v3), a `LearnRepository`, one app-wide `LearnViewModel`, and Compose screens (home, lesson, quiz, path) plus small hooks into Today and Me. Six content tasks write the 60 lessons as JSON, each checked for facts.

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01, Material 3), Room 2.6.1, kotlinx-serialization-json 1.7.3, navigation-compose 2.8.5, JUnit 5 (core), JUnit 4 + Robolectric sdk 34 + compose ui-test (app).

**Spec:** `docs/specs/2026-12-21-learn-design.md` (binding). Mockups: Subframe project 4c532a5918d4, pages "Learn · Home" 3a94e850-b05b-410e-a339-4c709aca67ec, "Learn · Lesson" a8059328-ebed-4cab-b59d-06db16483992, "Learn · Quiz" 33940577-0dc1-42be-bceb-f755f8f084cf, "Learn · Path" a5d6e631-5616-460a-a3aa-a5ecf594dcd5 (layout notes are handed to UI tasks as files). The spec wins where they differ.

## Global Constraints

- Work on branch `feat/learn`. No push, no PR, no tags. Commit by path. Every commit ends with exactly:
  `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>` and
  `Claude-Session: https://claude.ai/code/session_01QDhrBPDQv5yPqhNTyxMMdE`
- No model names anywhere in code, comments or commit text (other than that trailer).
- minSdk 26: no API above 26 without a guard (no `InputStream.readNBytes(int)`, no `LocalDate.ofInstant`).
- Colours only through `ui/theme` (Area, tokens); `NoHardCodedColoursTest` must stay green. Reuse `ui/components` (AppCard, HeroCard, IconCircle, Pills, Ring).
- Every user-visible string in `values/strings.xml` AND `values-ar/strings.xml`. British English. Layout mirrors in Arabic (bar, Back/Next, swipe).
- No religious content anywhere (lesson text, badge names, examples).
- Nothing personal leaves the phone; no new permissions; no notifications for Learn.
- Day = `ProgrammeRules.programmeDate(now)` (04:00 cutoff). Store dates only. Trust the device clock.
- Learn colour `Area.CYAN`. Path area keys: money→`cyan`, body→`grow`, how→`slate`, study→`focus`, history→`amber`, life→`reading`; unknown → CYAN. Icon keys `coin`, `heart`, `cog`, `brain`, `globe`, `chef`; unknown → `book`.
- Library base URL (unchanged): `https://raw.githubusercontent.com/Sayed5563/daily-life-app/main/app/src/main/assets/content/`. New files `learn/index.json` and `learn/paths/<id>.json`.
- Room goes v2 → v3, additive only; schema JSON exported to `app/schemas`.
- Full check before reporting a task done: `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` — all green.

## Review Focus

1. **Content update removes or adds a lesson in a started path** → old progress for the removed id is ignored, the path does not count as finished early or never; a review item for a removed question id is dropped. (Test in Task 2 `contentChangeKeepsProgressSane` and Task 5 `reviewForMissingQuestionIsDropped`.)
2. **Late-night use around 04:00** → a lesson finished at 02:30 counts for the previous programme date, so the next lesson opens at 04:00, not midnight. (Task 6 `finishAt0230CountsForYesterday`.)
3. **Rotation mid-quiz** → same option order, same locked answer, same question index; nothing saved twice. (Task 7 `rotationKeepsQuizState`.)
4. **Second finish of an already-finished lesson's quiz via back stack / double tap on "See result"** → saved once; best score only rises; review items only from the first finish. (Task 5 `finishTwiceKeepsFirstReviewsAndBestScore`, Task 7 `seeResultDoubleTapSavesOnce`.)
5. **A bad downloaded path file** (wrong lesson count, missing Arabic, bad correct index) → that path keeps its last good copy, every other path still loads. (Task 4 `badPathKeepsLastGoodCopy`.)

---

### Task 1: Fix the flaky FinishOnceTest

**Files:**
- Modify: `app/src/test/java/app/dailylife/programme/FinishOnceTest.kt` (and, only if the cause is in product code, the file it points to)

**Interfaces:** none new.

- [ ] **Step 1: Reproduce.** Run `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.programme.FinishOnceTest' --rerun-tasks` 10 times in a loop; record failures of `everyFinishedRunWithoutASeenMarkIsPendingOneAtATime`.
- [ ] **Step 2: Find the cause** (use superpowers:systematic-debugging). Likely an unsynchronised wait on a StateFlow or a test clock / main-looper race. Write the cause in the commit message.
- [ ] **Step 3: Fix it** with a deterministic wait (e.g. `waitUntil` on the compose rule, or `shadowOf(mainLooper).idle()` / `first { }` on the flow) — no `Thread.sleep`, no retries.
- [ ] **Step 4: Verify.** The same loop 20 times: 0 failures. Then the full check.
- [ ] **Step 5: Commit** `Fix flaky FinishOnceTest: <cause>`.

---

### Task 2: Core Learn model and rules

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/learn/Learn.kt` (model)
- Create: `core/src/main/kotlin/app/dailylife/core/learn/LearnRules.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/learn/LearnRulesTest.kt`

**Interfaces:**
- Consumes: `app.dailylife.core.programme.Text`.
- Produces (package `app.dailylife.core.learn`):

```kotlin
enum class LearnTopic { MONEY, BODY, HOW, STUDY, HISTORY, LIFE }
data class NumberRow(val label: Text, val value: Text)
data class LearnCard(val title: Text?, val paragraphs: List<Text>, val numbers: List<NumberRow>, val tip: Text?)
data class Question(val id: String, val question: Text, val options: List<Text>, val correct: Int, val why: Text)
data class Lesson(val id: String, val minutes: Int, val title: Text, val summary: Text, val cards: List<LearnCard>, val quiz: List<Question>)
/** [topic] null = a topic this app version does not know. */
data class LearnPath(val id: String, val version: Int, val topic: LearnTopic?, val area: String?, val icon: String?,
                     val title: Text, val description: Text, val lessons: List<Lesson>)
data class LessonProgress(val lessonId: String, val firstDone: LocalDate, val bestScore: Int, val lastDone: LocalDate)
data class ReviewItem(val questionId: String, val pathId: String, val lessonId: String, val due: LocalDate, val step: Int)

enum class LessonStatus { DONE, OPEN, WAITING, LOCKED }   // WAITING = next lesson, opens tomorrow
sealed interface TodayPick {
    data class Open(val path: LearnPath, val lesson: Lesson, val index: Int) : TodayPick
    data object DoneForToday : TodayPick
    data object AllDone : TodayPick
}

object LearnRules {
    const val REVIEW_LIMIT = 5
    fun sortPaths(paths: List<LearnPath>): List<LearnPath>
    fun statuses(path: LearnPath, progress: Map<String, LessonProgress>, today: LocalDate): List<LessonStatus>
    fun doneCount(path: LearnPath, progress: Map<String, LessonProgress>): Int
    fun isFinished(path: LearnPath, progress: Map<String, LessonProgress>): Boolean
    fun todayPick(paths: List<LearnPath>, progress: Map<String, Map<String, LessonProgress>>, today: LocalDate): TodayPick
    fun newReviews(pathId: String, lessonId: String, wrongQuestionIds: List<String>, today: LocalDate): List<ReviewItem>
    fun afterReview(item: ReviewItem, right: Boolean, today: LocalDate): ReviewItem?
    fun due(items: List<ReviewItem>, today: LocalDate, limit: Int = REVIEW_LIMIT): List<ReviewItem>
    fun streak(days: Set<LocalDate>, today: LocalDate): Int
    fun optionOrder(lessonId: String, questionId: String, date: LocalDate, count: Int): List<Int>
}
```

Rules to encode (from the spec):
- `sortPaths`: by topic ordinal, null topic after all known, then by id.
- `statuses`: lessons with progress are DONE. The first not-DONE lesson is OPEN if it is index 0 or the lesson before it has `firstDone < today`; otherwise WAITING. Every other not-DONE lesson is LOCKED. Progress whose lessonId is not in the path is ignored.
- `isFinished` = every lesson in the current path is DONE.
- `todayPick`: (1) all paths finished → AllDone. (2) Started = has any progress and not finished. Most recent = the started path with the greatest `lastDone` over its lessons (tie: sort order); if its next lesson is OPEN → Open. (3) Else the other started paths by oldest earliest `firstDone`; the first with an OPEN lesson → Open. (4) Else, if any started path exists → DoneForToday. (5) Else lesson 1 of the first unstarted path in sort order → Open.
- Review steps: new item step 1, due today+1. `afterReview` right: step 1 → step 2 due today+3; step 2 → step 3 due today+7; step 3 → null (leaves). Wrong: step 1 due today+1.
- `due`: `due <= today`, ordered by due then questionId, at most `limit`.
- `streak`: consecutive days ending today if today ∈ days, else ending yesterday; 0 if neither.
- `optionOrder`: a permutation of `0 until count`, from `java.util.Random(("$lessonId|$questionId|$date").hashCode().toLong())` shuffle; same inputs → same order.

- [ ] **Step 1: Write the failing tests** in `LearnRulesTest` (use a helper building a 10-lesson path with ids `l1..l10`):
  - `firstLessonOpenOthersLocked`: no progress → `[OPEN, LOCKED×9]`.
  - `nextLessonWaitsUntilTomorrow`: l1 done today → `[DONE, WAITING, LOCKED×8]`; same with today+1 → `[DONE, OPEN, …]`.
  - `clockBackKeepsLocked`: l1 firstDone = today+2 → l2 WAITING.
  - `contentChangeKeepsProgressSane`: progress for `old-lesson` (not in path) plus l1..l9 done long ago → doneCount 9, not finished, l10 OPEN; a path with an inserted lesson `l4b` after l4 and l1..l10 done → `l4b` OPEN, others DONE, not finished.
  - `todayPickPrefersMostRecent`, `todayPickFallsBackToOldestStarted`, `todayPickDoneForToday`, `todayPickNothingStartedGivesFirstPathInTopicOrder` (paths given out of order, one with null topic → MONEY path lesson 1), `todayPickAllDone`.
  - `reviewSteps`: new → step 1 due +1; right → step 2 due +3; right → step 3 due +7; right → null; wrong at step 3 → step 1 due +1.
  - `dueOldestFirstMaxFive`: 7 due items → 5, oldest first; a future item excluded.
  - `streakCounts`: {today, -1, -2} → 3; {-1, -2} → 2; {-2} → 0; {} → 0.
  - `optionOrderStableAndPermutation`: same args twice equal; sorted == `[0,1,2]`; over 20 different dates at least two different orders.
- [ ] **Step 2: Run** `./gradlew :core:test --tests 'app.dailylife.core.learn.*'` → FAIL (unresolved references).
- [ ] **Step 3: Implement** `Learn.kt` and `LearnRules.kt` with the signatures above.
- [ ] **Step 4: Run** the same command → PASS; then the full check.
- [ ] **Step 5: Commit** `Learn rules in core`.

---

### Task 3: Learn content format (parse, validate) and sample path

**Files:**
- Create: `app/src/main/java/app/dailylife/learn/LearnJson.kt`
- Create: `app/src/main/assets/content/learn/index.json` with `{"schema":1,"paths":[]}` (content tasks fill it)
- Create: `app/src/test/resources/learn/sample-path.json` (one valid 10-lesson path, short text, used by later tests)
- Test: `app/src/test/java/app/dailylife/learn/LearnJsonTest.kt`

**Interfaces:**
- Consumes: Task 2 model; `IndexEntry(id, version, file)` from `app.dailylife.programme.ContentJson`.
- Produces:

```kotlin
object LearnJson {
    const val LESSONS_PER_PATH = 10
    const val QUESTIONS_PER_LESSON = 3
    fun parseIndex(json: String): List<IndexEntry>?        // schema must be 1, key "paths"
    fun parsePath(json: String): LearnPath?                // null = invalid, never throws
    fun merge(vararg sources: List<LearnPath>): List<LearnPath>  // by id, highest version wins
}
```

JSON shape (keys exact): path `{id, version, topic, area, icon, title{en,ar}, description{en,ar}, lessons[]}`; lesson `{id, minutes, title, summary, cards[], quiz[]}`; card `{title?, paragraphs[], numbers?[{label,value}], tip?}`; question `{id, question, options[], correct, why}`. Topic strings `money|body|how|study|history|life` (unknown → null topic, still valid).

Validation → null when: any text missing `en` or `ar` or blank; lessons ≠ 10; cards not 2–6; a card with no paragraphs; quiz ≠ 3; options not 2–4; `correct` outside options; duplicate lesson ids or question ids within the path; minutes not 1–10; id not matching `[a-z0-9][a-z0-9-]{0,63}`.

- [ ] **Step 1: Write the failing tests:** `parsesSample` (10 lessons, 3 questions each, area/icon kept); `unknownTopicIsNullButValid`; one test per rejection above (`rejectsMissingArabic`, `rejectsNineLessons`, `rejectsOneCard`, `rejectsTwoQuestions`, `rejectsCorrectOutOfRange`, `rejectsDuplicateLessonId`, `rejectsDuplicateQuestionId`, `rejectsBadId`); `garbageReturnsNull` (`"{"`, `"[]"`, `""`); `indexNeedsSchema1`; `mergeHighestVersionWins`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.LearnJsonTest'` → FAIL.
- [ ] **Step 3: Implement** `LearnJson` with kotlinx-serialization `JsonObject` walking, like `ContentJson`.
- [ ] **Step 4: Run** → PASS; full check.
- [ ] **Step 5: Commit** `Learn content format`.

---

### Task 4: Shared library store and LearnLibrary

**Files:**
- Create: `app/src/main/java/app/dailylife/content/ContentStore.kt` (generic store: bundled + cached + 24 h refresh)
- Modify: `app/src/main/java/app/dailylife/programme/LibraryStore.kt` (delegate to `ContentStore`, public API unchanged)
- Create: `app/src/main/java/app/dailylife/learn/LearnLibrary.kt`
- Modify: `app/src/main/java/app/dailylife/AppContainer.kt` (`val learnLibrary`), `app/src/main/java/app/dailylife/MainActivity.kt` (warm up and `refreshIfDue()` like `programmeLibrary`)
- Test: `app/src/test/java/app/dailylife/learn/LearnLibraryTest.kt`; existing `LibraryStoreTest` must pass unchanged

**Interfaces:**
- Consumes: `LibraryFetcher.BASE`, `LibraryFetcher::get`, `LearnJson`.
- Produces:

```kotlin
class ContentStore<T>(
    context: Context, prefsName: String, folder: String,          // folder: "programmes" or "learn/paths"
    indexPath: String,                                             // "index.json" or "learn/index.json"
    parseIndex: (String) -> List<IndexEntry>?, parse: (String) -> T?, idOf: (T) -> String, versionOf: (T) -> Int,
    merge: (List<T>, List<T>) -> List<T>, fetch: suspend (String) -> String?, clock: Clock,
) { val items: StateFlow<List<T>>; fun item(id: String): T?; suspend fun refreshIfDue(): Boolean }

class LearnLibrary(context: Context, fetch: suspend (url: String) -> String?, clock: Clock) {
    val paths: StateFlow<List<LearnPath>>    // already sorted with LearnRules.sortPaths
    fun path(id: String): LearnPath?
    suspend fun refreshIfDue(): Boolean
}
```

Learn uses prefs `learn_library`, cache dir `filesDir/content/learn/paths`, safe entry rule `file == "learn/paths/<id>.json"` with the same id regex. Programmes keep prefs `programme_library` and dir `content/programmes` so existing caches still load.

- [ ] **Step 1: Write the failing tests** (Robolectric, fake fetch map, fixed clock, sample path from test resources): `loadsBundled` (index with the sample entry placed in the test's assets or via a bundled-loader seam), `newerVersionReplaces`, `badPathKeepsLastGoodCopy` (cached v2 good, fetched v3 has 9 lessons → still v2, other path v1→v2 still updates), `unsafeFileIgnored` (`../x.json`, `https://…`, `programmes/x.json`), `onlyOncePer24h`, `fetchFailureChangesNothing`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.LearnLibraryTest' --tests 'app.dailylife.programme.LibraryStoreTest'` → Learn tests FAIL, programme tests PASS.
- [ ] **Step 3: Implement** `ContentStore` by moving `LibraryStore`'s body into it (same order: index fetch, stamp time, safe check, version gate, parse, id match, atomic write, merge). `LibraryStore` and `LearnLibrary` become thin wrappers.
- [ ] **Step 4: Run** → all PASS; full check.
- [ ] **Step 5: Commit** `Shared content store; Learn library`.

---

### Task 5: Room v3 and LearnRepository

**Files:**
- Modify: `app/src/main/java/app/dailylife/data/Entities.kt`, `Daos.kt`, `AppDatabase.kt` (version 3, `learnDao()`), `Migrations.kt` (`MIGRATION_2_3`), `AppContainer.kt` (add migration, `val learn`)
- Create: `app/src/main/java/app/dailylife/learn/LearnRepository.kt`
- Generated: `app/schemas/app.dailylife.data.AppDatabase/3.json`
- Test: `app/src/test/java/app/dailylife/data/MigrationTest.kt` (add 2→3), `app/src/test/java/app/dailylife/learn/LearnRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 2 model and `LearnRules`.
- Produces:

Tables exactly as the spec: `learn_lessons(pathId, lessonId, firstDoneDate, bestScore, lastDoneDate)` PK (pathId, lessonId); `learn_reviews(questionId PK, pathId, lessonId, dueDate, step)`; `learn_days(date PK)`; `learn_paths_done(pathId PK, date)`. Dates as epoch-day `INTEGER`.

```kotlin
class LearnRepository(db: AppDatabase) {
    val progress: Flow<Map<String, Map<String, LessonProgress>>>   // pathId -> lessonId -> progress
    val reviews: Flow<List<ReviewItem>>
    val days: Flow<Set<LocalDate>>
    val pathsDone: Flow<Map<String, LocalDate>>
    /** One transaction: upsert lesson (best score = max, firstDone kept, lastDone = date); on FIRST finish only,
     *  insert reviews for wrongIds; add the day; if the path is now finished, insert into learn_paths_done (ignore if present). */
    suspend fun finishLesson(path: LearnPath, lessonId: String, score: Int, wrongIds: List<String>, date: LocalDate)
    /** Applies LearnRules.afterReview (null = delete) and adds the day. */
    suspend fun answerReview(item: ReviewItem, right: Boolean, date: LocalDate)
    /** Deletes review items whose questionId is no longer in any of [paths]. */
    suspend fun dropMissing(paths: List<LearnPath>)
}
```

- [ ] **Step 1: Write the failing tests:**
  - `MigrationTest.migrate2To3KeepsDataAndAddsTables`: a v2 DB with one programme run survives; the four tables exist and accept a row.
  - `finishTwiceKeepsFirstReviewsAndBestScore`: finish l1 score 1 wrong [q2,q3] → 2 reviews; finish again score 3 wrong [] same day+1 → best 3, firstDone unchanged, lastDone updated, still exactly the 2 original reviews; finish again score 0 → best stays 3.
  - `finishingLastLessonRecordsBadgeOnce`.
  - `badgeStaysAfterContentChange`: path finished, then progress queried against an 11-lesson version → `pathsDone` still has it.
  - `answerReviewStepsAndCountsDay`, `answerReviewRightAtStep3Deletes`.
  - `reviewForMissingQuestionIsDropped`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.data.MigrationTest' --tests 'app.dailylife.learn.LearnRepositoryTest'` → FAIL.
- [ ] **Step 3: Implement** entities, DAO (`@Upsert`/`@Insert(onConflict = IGNORE)`, `@Transaction`), `MIGRATION_2_3` SQL matching the generated schema exactly, and the repository.
- [ ] **Step 4: Run** → PASS; full check (schema file committed).
- [ ] **Step 5: Commit** `Learn tables (Room v3) and repository`.

---

### Task 6: LearnViewModel, Learn tab and Learn home

**Files:**
- Create: `app/src/main/java/app/dailylife/learn/LearnViewModel.kt`, `LearnHomeScreen.kt`, `LearnTheme.kt` (path area/icon helpers)
- Modify: `app/src/main/java/app/dailylife/ui/nav/AppNav.kt` (route `learn`, 4th tab between Grow and Me with `FeatherBookOpen`, tag `tab_learn`), `app/src/main/java/app/dailylife/ui/nav/Icons.kt` (add Feather `credit-card` and `heart`; icon keys map: coin→FeatherCreditCard, heart→FeatherHeart, cog→FeatherSettings, brain→FeatherZap, globe→FeatherGlobe, chef→FeatherCoffee, anything else→FeatherBookOpen), strings (EN+AR)
- Test: `app/src/test/java/app/dailylife/learn/LearnViewModelTest.kt`, `LearnHomeScreenTest.kt`; update the bottom bar test that counts tabs

**Interfaces:**
- Consumes: `LearnLibrary.paths`, `LearnRepository` flows, `LearnRules`, `ProgrammeRules.programmeDate`, `Clock`.
- Produces:

```kotlin
data class PathRow(val path: LearnPath, val done: Int, val next: Lesson?, val status: LessonStatus?, val finished: Boolean)
data class LearnHomeUi(
    val today: LocalDate, val streak: Int, val pick: TodayPick,
    val lastDone: LessonDone?,             // for the "Done for today" state: path, lesson, score
    val dueReviews: List<ReviewItem>,      // already limited to 5 and filtered to existing questions
    val started: List<PathRow>, val notStarted: List<PathRow>, val finished: List<PathRow>,
)
data class LessonDone(val path: LearnPath, val lesson: Lesson, val score: Int)
class LearnViewModel(library: LearnLibrary, repo: LearnRepository, clock: Clock) : ViewModel() {
    val ui: StateFlow<LearnHomeUi?>
    fun refreshDay()                       // called on resume and at the next 04:00, like ProgrammesViewModel
    suspend fun finishLesson(pathId: String, lessonId: String, score: Int, wrongIds: List<String>)
    suspend fun answerReview(item: ReviewItem, right: Boolean)
}
fun LearnPath.areaOf(): Area    // area key → Area, unknown → CYAN
fun LearnPath.iconOf(): ImageVector  // icon key → Feather icon, unknown → FeatherBookOpen
```

One app-wide instance created in `AppNav` like `ProgrammesViewModel`. On first collection it calls `repo.dropMissing(paths)` whenever the library changes.

Screen (from the Home mockup notes file): title "Learn", line "Five minutes. Something worth knowing.", streak pill "🔥 n" hidden at 0; HeroCard in Area.CYAN with the 3 states (Open / Done for today with score, "Next lesson tomorrow" and "Read again" / "All paths done"); Quick review row only when `dueReviews` not empty ("<n> questions you missed before · 1 min", "Go", plural strings); Your paths rows (icon circle in path tint, title, bar, "k/10", Start pill when its next lesson is OPEN); More paths 2-column grid ("10 lessons"); Finished group with ✓. Test tags: `learn_hero`, `learn_hero_start`, `learn_streak`, `learn_review`, `learn_path_<id>`, `learn_more_<id>`, `learn_finished_<id>`.

- [ ] **Step 1: Write the failing tests:**
  - VM: `finishAt0230CountsForYesterday` (clock 02:30 on 22 Dec → day saved 21 Dec; at 04:01 on 22 Dec lesson 2 OPEN); `pickFollowsRules` (smoke over 2 paths); `reviewsLimitedToFiveAndDropMissing`; `streakFromDays`.
  - Screen: `streakHiddenAtZero`; `heroOpenShowsStartAndLessonNofTen`; `heroDoneForToday`; `heroAllDone`; `reviewRowOnlyWhenDue`; `startedPathRowShowsProgressAndStart`; `fourTabsLearnBetweenGrowAndMe`; `arabicStringsPresent` (switch locale, hero text is Arabic).
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.*' --tests 'app.dailylife.ui.*'` → FAIL.
- [ ] **Step 3: Implement** VM, helpers, screen, tab, strings. Navigation callbacks: `onOpenLesson(pathId, lessonId)`, `onOpenReview()`, `onOpenPath(pathId)` (routes from Tasks 7–8; wire as no-ops guarded by route constants added now: `LEARN = "learn"`, `LEARN_LESSON = "learn/lesson/{pathId}/{lessonId}"`, `LEARN_QUIZ = "learn/quiz/{pathId}/{lessonId}"`, `LEARN_REVIEW = "learn/review"`, `LEARN_PATH = "learn/path/{pathId}"`).
- [ ] **Step 4: Run** → PASS; full check.
- [ ] **Step 5: Commit** `Learn tab and home`.

---

### Task 7: Lesson and Quiz screens (and review)

**Files:**
- Create: `app/src/main/java/app/dailylife/learn/LessonScreen.kt`, `QuizScreen.kt`, `QuizViewModel.kt`
- Modify: `AppNav.kt` (routes `LEARN_LESSON`, `LEARN_QUIZ`, `LEARN_REVIEW`; bottom bar hidden on all three), strings EN+AR
- Test: `app/src/test/java/app/dailylife/learn/LessonScreenTest.kt`, `QuizViewModelTest.kt`, `QuizScreenTest.kt`

**Interfaces:**
- Consumes: `LearnViewModel.finishLesson/answerReview`, `LearnLibrary.path`, `LearnRules.optionOrder`, `LearnPath.areaOf()`.
- Produces:

```kotlin
sealed interface QuizMode { data class Lesson(val pathId: String, val lessonId: String) : QuizMode; data object Review : QuizMode }
data class QuizUi(val index: Int, val total: Int, val question: Question, val order: List<Int>,
                  val picked: Int?, val results: List<Boolean>, val finished: Boolean, val score: Int)
class QuizViewModel(mode: QuizMode, learn: LearnViewModel, library: LearnLibrary, clock: Clock, saved: SavedStateHandle) : ViewModel() {
    val ui: StateFlow<QuizUi?>
    fun pick(displayIndex: Int)   // locks; review mode saves this answer at once
    fun next()                    // last question in lesson mode: saves once via finishLesson, then finished = true
}
@Composable fun LessonScreen(path: LearnPath, lesson: Lesson, readAgain: Boolean, onClose: () -> Unit, onStartQuiz: () -> Unit)
```

Lesson: ✕ close, segmented bar one segment per card, "<Path> · Lesson N", one card at a time (title, paragraphs, IN NUMBERS box rows in path tint, TIP box), Back/Next + horizontal swipe (mirrored in RTL); last card button "Start quiz", or "Done" when `readAgain` (read again shows no quiz and saves nothing). Closing saves nothing.

Quiz: ✕, 3-segment bar (green right / red wrong / grey to come), "Question k of 3", options in `order`; tap locks; picked wrong → red + "Your answer", right → green + "✓ Right", rest grey; WHY card; "Next question" / "See result". Result: "<k> of 3 right", short line, path progress, "Next lesson tomorrow" (or "Path finished!" with the badge name when it was the 10th), one "Back to Learn". Review mode: same screen over `LearnHomeUi.dueReviews`, "Question k of n", result "<k> of n right", no path line. State (index, picked, results, saved flag) lives in `SavedStateHandle`; the order comes from `optionOrder(lessonId, questionId, date of quiz start)` with that date saved too.

- [ ] **Step 1: Write the failing tests:**
  - `LessonScreenTest`: `nextBackAndLastButtonIsStartQuiz`; `swipeMoves`; `readAgainHasNoQuiz`; `numbersAndTipShown`; `closeSavesNothing` (repo empty after close).
  - `QuizViewModelTest`: `pickLocks` (second pick ignored); `scoreCountsRightAnswers` using the content-order correct index through a shuffled order; `seeResultDoubleTapSavesOnce` (two `next()` on the last question → one `finishLesson` call); `closingBeforeResultSavesNothing`; `rotationKeepsQuizState` (new VM from the same SavedStateHandle → same index, order, picked); `reviewSavesEachAnswer`.
  - `QuizScreenTest`: `wrongPickShowsYourAnswerRightAndWhy`; `resultShowsKofThree`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.*'` → FAIL.
- [ ] **Step 3: Implement** screens, VM, routes.
- [ ] **Step 4: Run** → PASS; full check.
- [ ] **Step 5: Commit** `Learn lesson and quiz`.

---

### Task 8: Path screen, Today card, Me badges

**Files:**
- Create: `app/src/main/java/app/dailylife/learn/PathScreen.kt`, `LearnTodayCard.kt`
- Modify: `AppNav.kt` (`LEARN_PATH`), `today/TodayScreen.kt` (card below programme cards, above Up next), `me/BadgesCard.kt` (add learn medals), `me/MeScreen.kt` (pass them), strings EN+AR
- Test: `app/src/test/java/app/dailylife/learn/PathScreenTest.kt`, `app/src/test/java/app/dailylife/today/TodayLearnCardTest.kt`, extend `app/src/test/java/app/dailylife/me/BadgesTest.kt`

**Interfaces:**
- Consumes: `LearnViewModel.ui`, `LearnRules.statuses`, `LearnRepository.pathsDone` (exposed via `LearnViewModel.badges: StateFlow<List<LearnBadge>>`).
- Produces:

```kotlin
data class LearnBadge(val pathId: String, val title: Text, val date: LocalDate, val area: Area)
fun BadgesCard(vm: ProgrammesViewModel, learnBadges: List<LearnBadge>, onOpenHistory: () -> Unit)  // learn medals after programme ones, by date
@Composable fun LearnTodayCard(vm: LearnViewModel, onOpen: (pathId: String, lessonId: String) -> Unit, modifier: Modifier = Modifier)
```

A badge whose path is no longer in the library still shows, with its id as a fallback title. The badge empty line shows only when both lists are empty.

Path screen: coloured header in the path's area ("‹ Learn", "Path · 10 lessons", title, description, bar "k of 10"); 10 rows — DONE (✓, "k of 3 right", tap → read again), OPEN (highlighted, "Today · N min", Start), WAITING (as locked but "Opens tomorrow"), LOCKED (grey, 🔒, title visible); footer "One new lesson a day. Finish all 10 to earn the badge." Today card: "Today's lesson" + title + "N min"; shown only when `pick` is `TodayPick.Open`.

- [ ] **Step 1: Write the failing tests:** `pathRowsShowStatuses`; `doneRowOpensReadAgain`; `waitingRowSaysOpensTomorrow`; `todayCardHiddenWhenDoneForToday`; `todayCardOpensLesson`; `learnMedalShownByPathName`; `badgeKeptWhenPathRemoved`; `emptyLineOnlyWhenNoBadgesAtAll`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.*' --tests 'app.dailylife.today.*' --tests 'app.dailylife.me.*'` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS; full check.
- [ ] **Step 5: Commit** `Learn path page, Today card and badges`.

---

### Tasks 9–14: Starter content, one path per task

| Task | id | topic | area | icon | Lessons (in order) |
|---|---|---|---|---|---|
| 9 | `money-basics` | money | cyan | coin | where money goes; the 50/30/20 budget; interest on interest; good debt, bad debt; credit scores; student loans (Plan 5 basics); spotting scams; payslips and tax; saving for emergencies; buying smart |
| 10 | `body-and-health` | body | grow | heart | sleep; caffeine; water; walking and the heart; muscles and protein; sugar and energy; screens and eyes; posture; stress; how habits form |
| 11 | `how-things-work` | how | slate | cog | the internet; Wi-Fi; phones and batteries; GPS; electricity at home; engines and electric cars; planes; fridges; search engines; how apps make money |
| 12 | `study-smarter` | study | focus | brain | active recall; spacing; the forgetting curve; focus and phones; Pomodoro; note-taking; sleep and memory; exam nerves; reading faster; teaching to learn |
| 13 | `history-and-world` | history | amber | globe | the printing press; the Industrial Revolution (and Leeds); the world wars in brief; the NHS; the internet's history; the Moon landing; Brexit in brief (facts only); world population; climate basics; big inventions |
| 14 | `life-skills` | life | reading | chef | cooking 5 basic meals; food safety; cleaning a room fast; laundry; basic first aid (999/111); fixing a blocked sink; renting (deposits, contracts); bills (council tax, energy); talking on the phone with confidence; planning a week |

**Files (each task):**
- Create: `app/src/main/assets/content/learn/paths/<id>.json`
- Modify: `app/src/main/assets/content/learn/index.json` (add `{"id":"<id>","version":1,"file":"learn/paths/<id>.json"}`)
- Test: `app/src/test/java/app/dailylife/learn/LearnStarterSetTest.kt` (created by Task 9, extended by each later task)

**Interfaces:**
- Consumes: Task 3 format (`LearnJson.parsePath` must accept the file).

Writing rules (from the spec): lesson ids `<path-prefix>-01..10` (e.g. `money-01`), question ids `<lesson id>-q1..q3`; 3–5 minutes each (`minutes` 3–5); 3–5 cards per lesson; one clear idea, a real example, one number or fact that sticks (use an IN NUMBERS box where there is a number); plain British English; natural Modern Standard Arabic (not word-for-word); UK context (£, NHS, UK law); figures current for 2026 and checkable against an official or well-known source (GOV.UK, NHS, ONS, Bank of England, Student Loans Company, Ofgem, FSA); money is general education, not advice; health is common, well-established guidance only; no religious content; each wrong option plausible; each `why` says why the right answer is right in 1–2 sentences. Path title/description, e.g. "Money basics" / "أساسيات المال".

- [ ] **Step 1: Write / extend the failing test** `LearnStarterSetTest`:
  - `indexListsExpectedPaths`: index ids == the ids added so far (Task 14: all six, in table order).
  - `everyBundledPathParses`: each file → `LearnJson.parsePath` non-null, id matches entry.
  - `lessonIdsFollowPattern` and `questionIdsFollowPattern`.
  - `minutesThreeToFive`, `threeToFiveCards`.
  - `noReligiousWords`: no EN text contains (case-insensitive, whole word) any of `god, allah, prayer, pray, quran, bible, church, mosque, islam, christian, religion, faith, ramadan, halal, haram` and no AR text contains `الله, صلاة, القرآن, مسجد, الإسلام, دين, رمضان, حلال, حرام`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests 'app.dailylife.learn.LearnStarterSetTest'` → FAIL.
- [ ] **Step 3: Write the path JSON** to the rules above. Record in the report every number/date used and its source (name + URL), one line each.
- [ ] **Step 4: Run** → PASS; full check.
- [ ] **Step 5: Commit** `Learn content: <path title>`.

Task review for these tasks also checks facts: every figure in the report's source list is right for the UK in 2026, every quiz answer is right, and no `why` contradicts its card. The Arabic is checked by Sayed before release (not a blocker for merge).

---

## After all tasks (controller, not a task)

- Final whole-branch review, one fix wave, full check.
- Merge `feat/learn` into `main` (fast-forward or merge commit), push, check CI.
- Bump version to 0.5.0 (versionCode 5), commit, push. Sayed checks the Arabic in the app, then publishes release v0.5.0 on the GitHub website; give him the APK link.
