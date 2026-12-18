# Daily Life App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the "Daily Life" Android app: a prayer-anchored day timeline, prayer reminders, time limits, a firm night app-lock, night reading, Daily challenge, My Skills, and progress. It is installed as an APK by Sayed and his friends and family.

**Architecture:** The project is one Gradle build with two modules.
- `core` is pure Kotlin/JVM with no Android imports. It holds every rule: prayer-time maths, day timelines, the lock and unlock rules, time limits, challenges, stats and alarm planning. It is tested with plain JUnit, so it builds without the Android SDK.
- `app` is Android: Jetpack Compose UI, Room and DataStore storage, AlarmManager alarms, an AccessibilityService for the app lock, and notifications. It calls `core` for every decision, so the Android code is mainly wiring and screens.
- Dependency injection is manual, through one `AppContainer`.

**Tech Stack:**
- Kotlin 2.0.21, Gradle 8.14.3 wrapper, AGP 8.7.3, KSP 2.0.21-1.0.28.
- Compose BOM 2024.12.01, navigation-compose 2.8.5, appcompat 1.7.0 (for per-app language).
- Room 2.6.1, DataStore Preferences 1.1.1.
- JUnit 5 for `core`; JUnit 4, Robolectric 4.14.1 and compose ui-test for `app`.
- GitHub Actions to build the APK.

**Spec:** `docs/specs/2026-12-18-daily-life-app-design.md`. Executors read it alongside this plan. Where the two differ, the spec's "Update: for friends and family too" section overrides its older Goals text: for example, "Gaming timer" becomes "Time limit" and "Today's 15" becomes "Daily challenge". The visual reference is the Subframe canvas "App screens", project `4c532a5918d4`, canvas `71576d56-64f2-42f3-b997-caa8546688f9`. Each UI task names its page IDs; read layout, copy and exact colours from the page code with Subframe's `get_page_info`.

## Global Constraints

**Platform and build**
- Android only. `minSdk 26`, `targetSdk 35`, `compileSdk 35`, JVM target 17. applicationId is `app.dailylife`. "Daily Life" is a placeholder name and lives in one string resource, `app_name`.
- No `INTERNET` permission. All data stays on the phone. No accounts, cloud, analytics, feeds or social features.
- Permissions are exactly these:
  - `POST_NOTIFICATIONS`
  - `USE_EXACT_ALARM`
  - `SCHEDULE_EXACT_ALARM` with `maxSdkVersion="32"`
  - `RECEIVE_BOOT_COMPLETED`
  - `ACCESS_COARSE_LOCATION`
  - `USE_FULL_SCREEN_INTENT`
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
  - `QUERY_ALL_PACKAGES` is not used. Use a `<queries>` launcher intent instead.
- Every user-visible string is a string resource, in both `values/strings.xml` (English, British spelling) and `values-ar/strings.xml` (Arabic). `android:supportsRtl="true"`. No hard-coded text in composables.

**Prayer times**
- Three slots: `FAJR`, `DHUHR_ASR`, `MAGHRIB_ISHA`.
- Ja'fari method: Fajr 16°, Maghrib 4° below horizon, Isha 14°, Ja'fari midnight (halfway from sunset to the next Fajr). The high-latitude rule defaults to `ANGLE_BASED`.
- Each slot runs from start to end: Fajr → sunrise; Dhuhr → sunset; Maghrib → Ja'fari midnight. Nudges apply to the start only and are clamped to −30..+30 minutes.

**Defaults**
- Prayer reminder 15 minutes before; options are 0 (off), 5, 10, 15, 20 and 30.
- Bedtime 23:00, wake 06:00. Locked apps default to `com.google.android.youtube`.
- Unlock rules: a 60-second wait, then typing the sentence, for 10 minutes. One unlock per night, across all apps.
- Time limit: one 15-minute extension per session. Minutes past the original limit are logged as overtime.

**Names**
- Tabs: Today / Grow / Me, in Arabic اليوم / تطوّر / أنا.
- Feature names: "Daily challenge" (التحدي اليومي) and "Time limit" (حدّ الوقت).
- Unlock sentence: EN `I choose to open {app} now`; AR `أختار أن أفتح {app} الآن`.

**Look**
- Colours: slate `#2E3A55`, night `#1F2433`, ground `#F6F7F8`, sand `#E8DCC4`, dusk `#C98A6B`, text `#1A1D22`, secondary text `#6B7280`, borders `#E3E6EA`. Read the rail and accent hexes from the Subframe Today page.
- Fonts: headings Inter Tight, body Inter. When the language is Arabic, every style uses Cairo. All are bundled TTFs, never downloadable fonts.

**Git**
- Repo at `/home/user/daily-life-app`.
- Every commit message ends with these two lines:
  ```
  Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
  Claude-Session: https://claude.ai/code/session_01QDhrBPDQv5yPqhNTyxMMdE
  ```
- No model names in code, comments or commits.
- No pull request unless Sayed asks for one.

**Building `app`**
- `app` needs the Android SDK (`ANDROID_HOME`). This container blocks dl.google.com.
- If the SDK is present, run app tests locally.
- Otherwise push the branch and run them on GitHub Actions (Task 1's workflow): `gh run watch`, then `gh run view --log-failed` on failure.

## Review Focus

These five failure modes are the most likely to hurt a real user and are not covered by normal-path tests. Each has a pinned test in the task that owns the code.

1. **Clock-change days (last Sunday of March and October).** Prayer times, reminders and the bedtime alarm must use that day's offset, not a cached one. Pinned in Task 2 (the 2027-03-28 and 2027-10-31 rows) and Task 9 (`bedtimeAlarmUsesNewOffsetAfterClocksGoBack`).
2. **The night window crosses midnight.** "One unlock per night" must not reset at 00:00, and an unlock used at 23:30 still counts at 02:00. Pinned in Task 6 (`unlockUsedBeforeMidnightStillCountsAfterMidnight`).
3. **Leaving the unlock screen during the 60-second wait.** Pressing Home or Back and coming back must restart the wait, otherwise the friction is a single tap. Pinned in Task 6 (`leavingDuringWaitRestartsTheWait`) and Task 16 (`leavingBlockActivityCancelsWait`).
4. **Summer evenings in Leeds.** Maghrib is 22:09 on 21 June, so prayer-anchored blocks land late or after bedtime. They must sort correctly and be marked, never dropped or crash. Pinned in Task 4 (`juneMaghribBlocksSortAndFlagAfterBedtime`).
5. **Phone restarts or the time zone changes.** Every alarm must be re-planned, otherwise prayer reminders silently stop. Pinned in Task 12 (`bootCompletedReschedulesAllAlarms`, `timeZoneChangeReschedules`).

---

## File Structure

```
daily-life-app/
  settings.gradle.kts            # includes :core always, :app only when an SDK is configured
  build.gradle.kts               # plugin versions via catalog, nothing else
  gradle/libs.versions.toml
  .github/workflows/android.yml  # core tests + app tests + debug APK on every push; signed release APK on tags v*
  docs/specs/…  docs/plans/…     # copies of the spec and this plan
  core/src/main/kotlin/app/dailylife/core/
    prayer/PrayerCalculator.kt   # sun maths → SolarTimes
    prayer/PrayerSchedule.kt     # slots, nudges, next prayer, on-time
    plan/Block.kt                # Block, Anchor, BlockKind, DayTemplate
    plan/Templates.kt            # built-in Student/Worker/Weekend/Empty blocks + week assignment
    plan/DayPlanner.kt           # blocks + prayers → ordered timeline
    limit/TimeLimit.kt           # session, extension, record
    lock/NightLock.kt            # window, night key, decide, unlock flow
    grow/Challenges.kt           # ChallengeIdea list (≥50, EN+AR) + picker
    grow/Skills.kt               # Skill, SkillStep, progress
    stats/Logs.kt                # log record types shared by stats and storage
    stats/Stats.kt               # week stats, heat-map levels, streaks
    alarm/AlarmPlanner.kt        # what alarms should exist now
    settings/AppSettings.kt      # settings value types
  app/src/main/java/app/dailylife/
    DailyLifeApp.kt  AppContainer.kt  MainActivity.kt
    ui/theme/…                   # colours, fonts, typography
    ui/nav/AppNav.kt             # routes + bottom bar
    data/…                       # Room db, DAOs, entities+mappers, SettingsStore, repositories
    alarm/…                      # AlarmScheduler, AlarmReceiver, SystemEventsReceiver, Notifications
    setup/…  today/…  limit/…  lock/…  reading/…  grow/…  me/…   # one folder per feature: screen + viewmodel
  app/src/main/res/font/ (inter, inter_tight, cairo), values/, values-ar/, xml/lock_service.xml
```

---

### Task 1: Repository, build and CI skeleton

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `.gitignore`, `core/build.gradle.kts`, `.github/workflows/android.yml`
- Create: `core/src/main/kotlin/app/dailylife/core/Version.kt`, `core/src/test/kotlin/app/dailylife/core/SmokeTest.kt`
- Copy: the spec and this plan into `docs/specs/` and `docs/plans/`

**Interfaces:**
- Produces: `./gradlew :core:test` works here. `:app` is included only when `local.properties` has `sdk.dir` or `ANDROID_HOME` is set. The CI workflow produces the artifact `daily-life-debug-apk`.

- [ ] **Step 1:** `mkdir /home/user/daily-life-app && cd` into it, then run `git init -b main`. Generate the wrapper with `gradle wrapper --gradle-version 8.14.3`.
- [ ] **Step 2: Write the failing test** `SmokeTest.coreVersionIsSet()`: `assertEquals("0.1.0", CORE_VERSION)`.
- [ ] **Step 3: Run** `./gradlew :core:test`. Expected: compilation FAIL, "Unresolved reference: CORE_VERSION".
- [ ] **Step 4: Implement**
  - `const val CORE_VERSION = "0.1.0"`.
  - `core` uses `kotlin("jvm")`, JUnit 5 (`junit-jupiter` 5.11.4 plus `junit-jupiter-params`) and `useJUnitPlatform()`.
  - `settings.gradle.kts` includes `:app` only when `System.getenv("ANDROID_HOME") != null || file("local.properties").readText().contains("sdk.dir")`.
- [ ] **Step 5: Run** `./gradlew :core:test`. Expected: BUILD SUCCESSFUL, 1 test passed.
- [ ] **Step 6: Write the workflow** `android.yml`.
  - On push and pull_request: temurin 21, `android-actions/setup-android@v3`, `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`, then upload `app/build/outputs/apk/debug/*.apk` as `daily-life-debug-apk`.
  - Leave the `:app` steps guarded with `if: hashFiles('app/build.gradle.kts') != ''` until Task 10.
- [ ] **Step 7: Commit** with the message "Project skeleton with core module and CI".

---

### Task 2: Prayer-time calculator (Ja'fari, high latitude)

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/prayer/PrayerCalculator.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/prayer/PrayerCalculatorTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class Coordinates(val latitude: Double, val longitude: Double)
  enum class HighLatRule { ANGLE_BASED, ONE_SEVENTH, NIGHT_MIDDLE }
  data class SolarTimes(val fajr: ZonedDateTime, val sunrise: ZonedDateTime, val dhuhr: ZonedDateTime,
                        val sunset: ZonedDateTime, val maghrib: ZonedDateTime, val isha: ZonedDateTime,
                        val midnight: ZonedDateTime)   // midnight may fall on date+1
  object PrayerCalculator {
      fun times(date: LocalDate, place: Coordinates, zone: ZoneId, rule: HighLatRule = HighLatRule.ANGLE_BASED): SolarTimes
  }
  ```

- [ ] **Step 1: Write the failing test.** The expected values come from the praytimes.org reference code: Jafari preset, `highLats` set to AngleBased, Leeds 53.8008, −1.5491, Europe/London.
  ```kotlin
  private val leeds = Coordinates(53.8008, -1.5491)
  private val london = ZoneId.of("Europe/London")
  private fun near(expected: String, actual: ZonedDateTime) {
      val d = abs(Duration.between(LocalTime.parse(expected), actual.toLocalTime()).toMinutes())
      assertTrue(d <= 1, "expected $expected, got ${actual.toLocalTime()}")
  }
  @ParameterizedTest @CsvSource(
      // date,      fajr,  sunrise, dhuhr, sunset, maghrib, isha, midnight
      "2027-03-20, 04:24, 06:09, 12:14, 18:19, 18:41, 19:50, 23:22",
      "2027-06-21, 02:45, 04:35, 13:08, 21:41, 22:09, 23:18, 00:13",
      "2027-12-21, 06:23, 08:22, 12:04, 15:47, 16:14, 17:31, 23:05",
      "2027-10-30, 06:16, 08:02, 12:50, 17:37, 18:00, 19:09, 23:57",
      "2027-03-28, 05:02, 06:50, 13:11, 19:34, 19:56, 21:07, 00:18",   // clocks went forward that morning
      "2027-10-31, 05:18, 07:04, 11:50, 16:35, 16:58, 18:07, 22:56")   // clocks went back that morning
  fun leedsJafariAngleBased(date: String, fajr: String, sunrise: String, dhuhr: String,
                            sunset: String, maghrib: String, isha: String, midnight: String) { /* near(...) for all 7 */ }
  @Test fun juneMidnightIsNextDay()      // times(2027-06-21).midnight.toLocalDate() == 2027-06-22
  @Test fun oneSeventhRuleInJune()       // rule=ONE_SEVENTH on 2027-06-21: fajr ≈ 03:36, maghrib ≈ 22:13, isha ≈ 22:40
  ```
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*PrayerCalculatorTest'`. Expected: FAIL, unresolved references.
- [ ] **Step 3: Implement `PrayerCalculator.times`** by porting the praytimes.org v2.3 algorithm.
  - Use the Julian date at local noon to compute the sun's declination and equation of time.
  - `midday = 12 − eqt`.
  - `timeForAngle(a, ccw) = midday ∓ acos((−sin a − sin δ sin φ)/(cos δ cos φ))/15`.
  - Sunrise and sunset use 0.833°.
  - Do one refinement pass using the first-pass times, as the reference does.
  - Convert to the zone with `date.atStartOfDay(zone)` plus fractional hours, adjusted by `zoneOffsetHoursOnThatDate − lng/15`. Do not use a fixed offset.
  - High-latitude rule:
    - `night = (sunrise_next − sunset)`.
    - `portion = night × factor`, where factor is `angle/60` for ANGLE_BASED, `1/7` for ONE_SEVENTH and `1/2` for NIGHT_MIDDLE.
    - If Fajr is NaN or earlier than `sunrise − portion(16°)`, set it to that. Do the same for Isha (`sunset + portion(14°)`) and Maghrib (`sunset + portion(4°)`).
  - Midnight is `sunset + (fajr + 24h − sunset)/2`.
  - Round to the nearest minute.
- [ ] **Step 4: Run** the same command. Expected: PASS, 8 tests.
- [ ] **Step 5: Commit** with the message "Ja'fari prayer-time calculator with high-latitude rule".

---

### Task 3: Prayer slots, nudges, next prayer, on-time

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/prayer/PrayerSchedule.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/prayer/PrayerScheduleTest.kt`

**Interfaces:**
- Consumes: `PrayerCalculator.times`, `Coordinates`, `HighLatRule` (Task 2).
- Produces:
  ```kotlin
  enum class PrayerSlot { FAJR, DHUHR_ASR, MAGHRIB_ISHA }
  data class SlotTime(val slot: PrayerSlot, val start: ZonedDateTime, val end: ZonedDateTime)
  data class PrayerDay(val date: LocalDate, val slots: List<SlotTime>) { operator fun get(slot: PrayerSlot): SlotTime }
  data class NextPrayer(val slot: PrayerSlot, val at: ZonedDateTime, val remaining: Duration)
  object PrayerSchedule {
      fun day(date: LocalDate, place: Coordinates, zone: ZoneId, nudges: Map<PrayerSlot, Int> = emptyMap(),
              rule: HighLatRule = HighLatRule.ANGLE_BASED): PrayerDay
      fun next(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay): NextPrayer   // first slot whose start > now
      fun isWithinSlot(slot: SlotTime, at: ZonedDateTime): Boolean                       // start <= at <= end
      fun clampNudge(minutes: Int): Int                                                  // -30..30
  }
  ```

- [ ] **Step 1: Write the failing tests** for Leeds on 2027-03-20.
  - `slotsSpanStartToEnd`: FAJR is 04:24–06:09, DHUHR_ASR 12:14–18:19, MAGHRIB_ISHA 18:41–23:22. Use ±1 minute.
  - `nudgeMovesStartOnly`: `nudges = mapOf(MAGHRIB_ISHA to 3)` gives a start ≈ 18:44 and an end still ≈ 23:22.
  - `nudgeIsClamped`: `clampNudge(45) == 30` and `clampNudge(-45) == -30`.
  - `nextAtLunchIsMaghrib`: at 13:42 the result is MAGHRIB_ISHA, `remaining` ≈ 4h59m.
  - `nextLateEveningIsTomorrowsFajr`: at 23:30 the result is FAJR, dated 2027-03-21.
  - `withinSlot`: DHUHR_ASR at 18:00 is true; at 18:30 it is false.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*PrayerScheduleTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** `PrayerSchedule` as specified in the interface.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Prayer slots, nudges and next-prayer countdown".

---

### Task 4: Blocks, templates and the day timeline

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/plan/Block.kt`, `plan/Templates.kt`, `plan/DayPlanner.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/plan/DayPlannerTest.kt`, `TemplatesTest.kt`

**Interfaces:**
- Consumes: `PrayerDay`, `PrayerSlot` (Task 3).
- Produces:
  ```kotlin
  enum class BlockKind { RUN, SHOWER, STUDY, WORK, CLEANING, READING, GAMING, FREE_TIME, COOKING, CENTRE, FRIENDS, NIGHT_READING, CUSTOM }
  sealed interface Anchor {
      data class Clock(val time: LocalTime) : Anchor
      data class AfterPrayer(val slot: PrayerSlot, val minutes: Int) : Anchor
  }
  data class Block(val id: String, val kind: BlockKind, val customTitle: String? = null, val anchor: Anchor,
                   val durationMinutes: Int, val timeLimitMinutes: Int? = null)
  enum class DayTemplate { STUDENT, WORKER, WEEKEND, EMPTY }
  object Templates {
      fun blocks(t: DayTemplate): List<Block>
      fun weekAssignment(chosen: DayTemplate): Map<DayOfWeek, DayTemplate>
  }
  sealed interface TimelineItem { val start: ZonedDateTime
      data class Prayer(val slot: SlotTime) : TimelineItem
      data class Planned(val block: Block, override val start: ZonedDateTime, val end: ZonedDateTime, val afterDayEnd: Boolean) : TimelineItem
  }
  object DayPlanner {
      fun blocksFor(date: LocalDate, week: Map<DayOfWeek, DayTemplate>, templateBlocks: Map<DayTemplate, List<Block>>,
                    overrides: Map<LocalDate, List<Block>>): List<Block>
      fun timeline(blocks: List<Block>, prayers: PrayerDay, zone: ZoneId, bedtime: LocalTime): List<TimelineItem>
  }
  ```

- [ ] **Step 1: Write the failing tests.** The built-in templates are fixed values.

  The format below is kind, then anchor, then duration in minutes, then the limit (if any). `+N` means after that prayer.

  | Template | Blocks |
  |---|---|
  | STUDENT | RUN 07:00 30 · SHOWER 07:30 15 · STUDY 08:00 180 · READING DHUHR_ASR+30 30 · GAMING 15:00 120 limit 120 · COOKING MAGHRIB_ISHA+30 45 · FRIENDS 21:00 90 · NIGHT_READING 22:30 30 |
  | WORKER | RUN 06:30 30 · SHOWER 07:00 15 · WORK 08:30 480 · READING MAGHRIB_ISHA+20 30 · FREE_TIME 20:00 60 limit 60 · NIGHT_READING 22:30 30 |
  | WEEKEND | RUN 08:00 45 · SHOWER 08:45 15 · CLEANING 09:30 60 · READING DHUHR_ASR+30 45 · GAMING 15:00 120 limit 120 · CENTRE MAGHRIB_ISHA+30 90 · FRIENDS 21:00 90 · NIGHT_READING 22:30 30 |
  | EMPTY | no blocks |

  Tests:
  - `studentTemplateKindsInOrder`: kinds are exactly the STUDENT row, and GAMING has `timeLimitMinutes == 120`.
  - `weekAssignment`: STUDENT and WORKER map Mon–Fri to themselves and Sat/Sun to WEEKEND. WEEKEND and EMPTY map all seven days to themselves.
  - `overrideWinsOverTemplate`: a date in `overrides` returns exactly the override list.
  - `studentTimelineMarch`: with prayers from `PrayerSchedule.day(2027-03-20, Leeds)` and bedtime 23:00, the order is FAJR, RUN, SHOWER, STUDY, DHUHR_ASR, READING (≈12:44), GAMING, MAGHRIB_ISHA, COOKING (≈19:11), FRIENDS, NIGHT_READING.
  - `juneMaghribBlocksSortAndFlagAfterBedtime`: on 2027-06-21, COOKING (≈22:39) comes after NIGHT_READING (22:30) with `afterDayEnd=false`. An extra block `AfterPrayer(MAGHRIB_ISHA, 90)` (≈23:39) is present with `afterDayEnd=true`.
  - `prayerBeforeBlockAtSameMinute`: a block at exactly the Dhuhr start sorts after the prayer.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*plan*'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Block ids in templates are stable strings, `"<template>-<kind>"`.
  - `timeline` sorts by start. Ties go prayer first, then list order.
  - `afterDayEnd = start.toLocalTime() >= bedtime && start.toLocalDate() == prayers.date`, or the start is on the next date.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Routine blocks, built-in day templates and timeline".

---

### Task 5: Time limit sessions

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/limit/TimeLimit.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/limit/TimeLimitTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class TimeLimitSession(val blockId: String, val startedAt: Instant, val limitMinutes: Int, val extended: Boolean = false) {
      val endsAt: Instant
      fun extend(): TimeLimitSession?          // null when already extended; adds EXTENSION_MINUTES = 15
      fun finish(now: Instant): TimeLimitRecord
  }
  data class TimeLimitRecord(val blockId: String, val startedAt: Instant, val plannedMinutes: Int, val usedMinutes: Int, val overtimeMinutes: Int)
  ```

- [ ] **Step 1: Write the failing tests.** All use a session started at 15:00 with `limit=120`.
  - `endsAtIsStartPlusLimit`: ends at 17:00.
  - `extendOnceAddsFifteen`: ends at 17:15 and `extended == true`.
  - `secondExtendIsRefused`: `extend()?.extend() == null`.
  - `finishAfterExtensionLogsOvertime`: finishing at 17:10 gives used 130, overtime 10, planned 120.
  - `finishEarlyNoOvertime`: finishing at 16:00 gives used 60, overtime 0.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*TimeLimitTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** as specified. Minutes are whole minutes, rounded down.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Time limit sessions with one extension".

---

### Task 6: Night lock rules and the unlock flow

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/lock/NightLock.kt`, `core/src/main/kotlin/app/dailylife/core/settings/AppSettings.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/lock/NightLockTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  enum class Lang { EN, AR }
  data class NightLockSettings(val bedtime: LocalTime = LocalTime.of(23, 0), val wake: LocalTime = LocalTime.of(6, 0),
                               val lockedPackages: Set<String> = setOf("com.google.android.youtube"), val enabled: Boolean = true)
  data class ActiveUnlock(val pkg: String, val until: Instant)
  data class WaitState(val pkg: String, val since: Instant)
  data class LockState(val unlocksUsed: Map<LocalDate, Int> = emptyMap(), val active: ActiveUnlock? = null, val wait: WaitState? = null)
  sealed interface LockDecision { data object Allow : LockDecision; data class Block(val unlocksLeft: Int) : LockDecision }
  object NightLock {
      const val WAIT_SECONDS = 60L; const val UNLOCK_MINUTES = 10L; const val UNLOCKS_PER_NIGHT = 1
      fun inWindow(t: LocalTime, s: NightLockSettings): Boolean
      fun nightKey(t: LocalDateTime, s: NightLockSettings): LocalDate     // time < wake → previous date
      fun decide(pkg: String, now: ZonedDateTime, s: NightLockSettings, state: LockState): LockDecision
      fun startWait(pkg: String, now: ZonedDateTime, s: NightLockSettings, state: LockState): LockState?  // null when none left
      fun cancelWait(state: LockState): LockState
      fun canSubmit(now: Instant, state: LockState): Boolean
      fun sentence(appLabel: String, lang: Lang): String
      fun submit(typed: String, appLabel: String, lang: Lang, now: ZonedDateTime, s: NightLockSettings, state: LockState): LockState? // null = rejected
  }
  ```
  `AppSettings` (same file set, used by `app`):
  ```kotlin
  data class Place(val name: String, val coordinates: Coordinates, val zone: ZoneId)
  data class AppSettings(val lang: Lang = Lang.EN, val place: Place? = null, val nudges: Map<PrayerSlot, Int> = emptyMap(),
                         val reminderMinutes: Int = 15, val highLat: HighLatRule = HighLatRule.ANGLE_BASED,
                         val lock: NightLockSettings = NightLockSettings(), val week: Map<DayOfWeek, DayTemplate> = Templates.weekAssignment(DayTemplate.STUDENT),
                         val setupDone: Boolean = false)
  ```

- [ ] **Step 1: Write the failing tests.** Use the default settings unless a test says otherwise. Let `yt = "com.google.android.youtube"`.
  - `windowCrossesMidnight`: 22:59 is false, 23:00 true, 02:00 true, 06:00 false.
  - `windowAfterMidnightBedtime`: with bedtime 00:30, 00:30 is true and 23:50 false.
  - `nightKey`: 2027-03-21T02:00 gives 2027-03-20; 2027-03-20T23:30 gives 2027-03-20.
  - `decide`:
    - `yt` at 23:30 is `Block(1)`.
    - `com.whatsapp` at 23:30 is `Allow`.
    - `yt` at 22:00 is `Allow`.
    - With `enabled=false` the result is `Allow`.
  - `waitThenSubmit`:
    - `startWait` at T. `canSubmit` at T+59s is false; at T+60s it is true.
    - `submit("I choose to open YouTube", …)` returns null.
    - `submit("  i choose to open youtube   now ", …)` at T+70s gives an active unlock until T+70s+10min and `unlocksUsed[night] == 1`.
  - `submitTooEarlyIsRejected`: submitting the right text at T+30s returns null.
  - `unlockedAppIsAllowedUntilExpiry`: `decide` returns `Allow` before `until` and `Block(0)` after it.
  - `noSecondUnlockSameNight`: `startWait` after one use returns null.
  - `unlockUsedBeforeMidnightStillCountsAfterMidnight`: a use at 23:30 means `startWait` at 02:00 the next calendar day returns null. On the following night at 23:30, `startWait` is allowed.
  - `leavingDuringWaitRestartsTheWait`: `startWait` at T, `cancelWait`, `startWait` at T+31s. `canSubmit` at T+61s is false; at T+91s it is true.
  - `arabicSentence`: `sentence("يوتيوب", AR) == "أختار أن أفتح يوتيوب الآن"`.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*NightLockTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `submit` compares text after trimming, collapsing runs of whitespace and ignoring case. It requires `canSubmit`.
  - The unlock applies only to `wait.pkg`. It clears `wait` and increments `unlocksUsed[nightKey]`.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Night lock window and deliberate unlock rules".

---

### Task 7: Daily challenge ideas and My Skills

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/grow/Challenges.kt`, `grow/Skills.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/grow/ChallengesTest.kt`, `SkillsTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  enum class ChallengeType { NEW, UNCOMFORTABLE, UNEXPECTED }
  data class ChallengeIdea(val id: String, val type: ChallengeType, val en: String, val ar: String)
  object ChallengeIdeas { val all: List<ChallengeIdea> }
  object ChallengePicker { fun forDate(date: LocalDate, recentlyDone: Set<String>, skip: Int): ChallengeIdea }
  data class SkillStep(val id: String, val title: String, val done: Boolean = false)
  data class Skill(val id: String, val name: String, val steps: List<SkillStep>) {
      fun nextStep(): SkillStep?; fun progress(): Pair<Int, Int>; fun complete(stepId: String): Skill
  }
  ```

- [ ] **Step 1: Write the failing tests.**
  - `atLeastFiftyIdeas`: `all.size >= 50`, each type has at least 15, ids are unique, and `en` and `ar` are non-blank.
  - `sameIdeaAllDay`: `forDate(d, ∅, 0)` returns the same idea twice.
  - `anotherIdeaChanges`: `skip=1` differs from `skip=0`.
  - `recentlyDoneExcluded`: excluding every id except one always returns that one.
  - `nextStepIsFirstUndone`: for steps done, done, not done, not done, `nextStep` is the third and `progress() == 2 to 4`.
  - `completeMarksStep`: `complete(third).nextStep()` is the fourth.
  - `finishedSkillHasNoNextStep`.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*grow*'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The picker shuffles the eligible list with `Random(date.toEpochDay())` and returns index `skip % size`.
  - Write at least 50 ideas. Each must be doable in 15 minutes, free, safe, alone or with others, and fine for a Muslim audience (no music or haram settings). Examples by type:
    - NEW: "Cook something you have never cooked".
    - UNCOMFORTABLE: "Cold shower for the last 2 minutes", "Start a conversation with someone new at the centre".
    - UNEXPECTED: "Walk a street in Leeds you've never been on".
  - Each idea needs a natural Arabic version.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Daily challenge ideas and skill paths".

---

### Task 8: Logs and progress stats

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/stats/Logs.kt`, `stats/Stats.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/stats/StatsTest.kt`

**Interfaces:**
- Consumes: `PrayerSlot`, `TimeLimitRecord`.
- Produces:
  ```kotlin
  data class PrayerMark(val date: LocalDate, val slot: PrayerSlot, val onTime: Boolean)
  data class ReadingEntry(val date: LocalDate, val bookId: String, val pages: Int, val minutes: Int)
  data class ChallengeEntry(val date: LocalDate, val ideaId: String?, val skillStepId: String?, val text: String, val done: Boolean, val note: String = "")
  data class PracticeEntry(val date: LocalDate, val skillId: String, val stepId: String?, val minutes: Int, val note: String = "")
  data class LockOffEvent(val at: Instant)
  data class Logs(val prayers: List<PrayerMark>, val limits: List<Pair<LocalDate, TimeLimitRecord>>, val reading: List<ReadingEntry>,
                  val challenges: List<ChallengeEntry>, val practice: List<PracticeEntry>, val lockOff: List<LockOffEvent>)
  enum class Habit { PRAYERS, READING, CHALLENGE, SKILLS }
  data class WeekStats(val prayersOnTime: Int, val prayersTotal: Int, val limitPlannedMinutes: Int, val limitUsedMinutes: Int,
                       val overtimeMinutes: Int, val pages: Int, val challengesDone: Int, val practiceMinutes: Int, val lockOffCount: Int)
  object Stats {
      fun week(start: LocalDate, logs: Logs, zone: ZoneId): WeekStats            // 7 days from start; prayersTotal = 21
      fun heatLevel(habit: Habit, date: LocalDate, logs: Logs): Int               // 0..3
      fun month(habit: Habit, month: YearMonth, logs: Logs): Map<LocalDate, Int>
      fun streak(habit: Habit, today: LocalDate, logs: Logs): Int
  }
  ```

- [ ] **Step 1: Write the failing tests.**
  - `weekCountsOnTimePrayersOnly`: 19 marks with `onTime=true` and 2 with `false` give `19/21`.
  - `weekSumsLimits`: records of planned 120/used 130/overtime 10 and planned 180/used 120 give 300 / 250 / 10.
  - `heatLevels`:
    - PRAYERS level is the count of on-time prayers that day (0–3).
    - READING pages: 0→0, 1–9→1, 10–24→2, ≥25→3.
    - CHALLENGE: done→3, otherwise 0.
    - SKILLS minutes: 0→0, 1–14→1, 15–29→2, ≥30→3.
  - `streakAllowsTodayNotYetDone`: days with level > 0 on D-3..D-1 and nothing today give a streak of 3. For PRAYERS a day counts only at level 3.
  - `streakBreaksOnGap`.
  - `monthHasEveryDay`: `month(…, 2027-02)` has 28 keys.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*StatsTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** as specified.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Log types, weekly stats, heat-map levels, streaks".

---

### Task 9: Alarm planner

**Files:**
- Create: `core/src/main/kotlin/app/dailylife/core/alarm/AlarmPlanner.kt`
- Test: `core/src/test/kotlin/app/dailylife/core/alarm/AlarmPlannerTest.kt`

**Interfaces:**
- Consumes: `PrayerDay`, `TimeLimitSession`, `NightLockSettings`.
- Produces:
  ```kotlin
  sealed interface AlarmKind {
      data class PrayerReminder(val slot: PrayerSlot) : AlarmKind
      data class PrayerStart(val slot: PrayerSlot) : AlarmKind
      data object Bedtime : AlarmKind
      data object TimeLimitEnd : AlarmKind
  }
  data class PlannedAlarm(val requestCode: Int, val at: ZonedDateTime, val kind: AlarmKind)
  object AlarmPlanner {
      fun plan(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay, reminderMinutes: Int,
               lock: NightLockSettings, activeLimit: TimeLimitSession?): List<PlannedAlarm>
  }
  ```
  Request codes are fixed:
  - Reminders: FAJR 101, DHUHR_ASR 102, MAGHRIB_ISHA 103.
  - Starts: 111, 112, 113.
  - Bedtime 120.
  - Time limit 130.

- [ ] **Step 1: Write the failing tests.** Build `PrayerDay` values by hand, so these tests don't depend on Task 2's maths. Today has Fajr 04:24, Dhuhr 12:14, Maghrib 18:41; tomorrow has Fajr 04:22, Dhuhr 12:14, Maghrib 18:43.
  - `afternoonPlan` at 2027-03-20T13:00 with reminder 15:
    - contains reminder 103 at 18:26 and start 113 at 18:41;
    - contains Fajr reminder 101 at 2027-03-21T04:07 and start 111 at 04:22;
    - contains Dhuhr 102/112 for tomorrow;
    - contains Bedtime 120 at 2027-03-20T23:00;
    - has 7 alarms, all after `now`.
  - `reminderZeroMeansNoReminders`: no `PrayerReminder` kinds.
  - `reminderAlreadyPassedButStartAhead`: at 18:30, 103 moves to tomorrow (18:28) while 113 stays today (18:41).
  - `lockDisabledNoBedtime`: with `lock.enabled=false` there is no Bedtime alarm.
  - `activeLimitAddsEnd`: there is a `TimeLimitEnd` alarm at `endsAt`.
  - `bedtimeAlarmUsesNewOffsetAfterClocksGoBack`: at 2027-10-30T23:30 BST, Bedtime is at 2027-10-31T23:00 GMT, which is `toInstant()` 23:00Z.
- [ ] **Step 2: Run** `./gradlew :core:test --tests '*AlarmPlannerTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** as specified. Each kind gets its next future occurrence, taken from today and otherwise from tomorrow.
- [ ] **Step 4: Run** `./gradlew :core:test`. Expected: PASS, the whole core suite.
- [ ] **Step 5: Commit** with the message "Alarm planner for reminders, bedtime and time limits".

---

### Task 10: Android app shell, theme, tabs and language

**Files:**
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `DailyLifeApp.kt`, `AppContainer.kt` (empty holder for now), `MainActivity.kt`
- Create: `ui/theme/Color.kt`, `ui/theme/Type.kt`, `ui/theme/Theme.kt`, `ui/nav/AppNav.kt`
- Create: `res/font/inter_*.ttf`, `inter_tight_*.ttf`, `cairo_*.ttf`, `res/values/strings.xml`, `res/values-ar/strings.xml`, `res/xml/locales_config.xml`
- Test: `app/src/test/java/app/dailylife/ui/nav/AppNavTest.kt`

**Interfaces:**
- Consumes: the `core` module as `implementation(project(":core"))`.
- Produces:
  - `DailyLifeTheme(lang: Lang, content: @Composable () -> Unit)`.
  - Route constants in `Routes`: `TODAY="today"`, `GROW="grow"`, `ME="me"`, `READING="reading"`, `SETUP="setup"`, `SETTINGS_PRAYER`, `SETTINGS_DAYS`, `SETTINGS_LOCK`, `SETTINGS_LANGUAGE`, `SETTINGS_HELP`.
  - `fun setAppLanguage(lang: Lang)`, which calls `AppCompatDelegate.setApplicationLocales`.

- [ ] **Step 1: Android SDK.**
  - If dl.google.com is reachable, install the command-line tools into `/opt/android-sdk`.
  - Run `sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"`.
  - Export `ANDROID_HOME`.
  - Otherwise use CI, as described in Global Constraints.
- [ ] **Step 2: Write the failing Robolectric test** `AppNavTest`. Use `@Config(sdk = [34])` and `createAndroidComposeRule<MainActivity>()`; the stub screens show their tab name.
  - `showsThreeTabs`: the nodes with text "Today", "Grow" and "Me" exist, and clicking "Grow" shows the Grow stub.
  - `arabicIsRightToLeft` with `@Config(qualifiers = "ar")`: "اليوم" is shown, and `LocalLayoutDirection.current == Rtl`.
- [ ] **Step 3: Run** `./gradlew :app:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 4: Implement.**
  - Manifest: the permissions from Global Constraints; `localeConfig`; the `AppLocalesMetadataHolderService` with `autoStoreLocales=true`.
  - `MainActivity` extends `AppCompatActivity`. It shows the Scaffold with the bottom bar for Today/Grow/Me, using Feather-style icons: calendar, sprout, user.
  - Fonts come from `raw.githubusercontent.com/google/fonts` (the OFL folders `inter`, `intertight`, `cairo`), with Regular, Medium and SemiBold weights. Typography switches the family to Cairo when the language is AR.
  - Read the colours and the tab bar look from Subframe page `683360d2-86bf-4850-bdf7-adba6e42aa55`.
- [ ] **Step 5: Run** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, and the APK is built.
- [ ] **Step 6:** Remove the `hashFiles` guard from the workflow. **Commit** with the message "Android shell with theme, three tabs and English/Arabic".

---

### Task 11: Storage: Room, settings and repositories

**Files:**
- Create: `data/AppDatabase.kt`, `data/Entities.kt`, `data/Daos.kt`, `data/Mappers.kt`, `data/SettingsStore.kt`, `data/PlanRepository.kt`, `data/LogRepository.kt`, `data/LibraryRepository.kt`
- Modify: `AppContainer.kt`
- Test: `app/src/test/java/app/dailylife/data/RepositoriesTest.kt`

**Interfaces:**
- Consumes: the core types from Tasks 3–8.
- Produces:
  ```kotlin
  class SettingsStore(context: Context) { val settings: Flow<AppSettings>; suspend fun update(f: (AppSettings) -> AppSettings)
      val lockState: Flow<LockState>; suspend fun updateLock(f: (LockState) -> LockState)
      val activeLimit: Flow<TimeLimitSession?>; suspend fun setActiveLimit(s: TimeLimitSession?) }
  class PlanRepository(db: AppDatabase) { fun templateBlocks(): Flow<Map<DayTemplate, List<Block>>>
      fun overrides(from: LocalDate, to: LocalDate): Flow<Map<LocalDate, List<Block>>>
      suspend fun saveTemplate(t: DayTemplate, blocks: List<Block>); suspend fun saveOverride(date: LocalDate, blocks: List<Block>)
      fun doneBlockIds(date: LocalDate): Flow<Set<String>>; suspend fun setBlockDone(date: LocalDate, blockId: String, done: Boolean)
      suspend fun seedIfEmpty() }                     // inserts Templates.blocks for all four templates once
  class LogRepository(db: AppDatabase) { fun logs(from: LocalDate, to: LocalDate): Flow<Logs>
      suspend fun markPrayer(m: PrayerMark); suspend fun addLimit(date: LocalDate, r: TimeLimitRecord)
      suspend fun addReading(e: ReadingEntry); suspend fun saveChallenge(e: ChallengeEntry)
      suspend fun addPractice(e: PracticeEntry); suspend fun addLockOff(e: LockOffEvent) }
  data class Book(val id: String, val title: String, val totalPages: Int?, val currentPage: Int)
  class LibraryRepository(db: AppDatabase) { val currentBook: Flow<Book?>; suspend fun saveBook(b: Book); suspend fun setCurrent(id: String)
      val skills: Flow<List<Skill>>; suspend fun saveSkill(s: Skill); suspend fun deleteSkill(id: String) }
  class AppContainer(context: Context, val clock: java.time.Clock = Clock.systemDefaultZone()) { val settings; val plan; val logs; val library }
  ```
  - Anchors and step lists are stored as JSON with kotlinx-serialization, version 1.7.3, through Room `TypeConverter`s.
  - `PrayerMark` has a unique key on (date, slot), so marking again replaces it.

- [ ] **Step 1: Write the failing tests.** Use Robolectric, an in-memory Room database and a temp-file DataStore.
  - `settingsRoundTrip`: an update to Arabic, Leeds and nudges `{MAGHRIB_ISHA: 2}` reads back equal.
  - `seedOnceOnly`: calling `seedIfEmpty()` twice leaves STUDENT with 8 blocks.
  - `overrideStoredPerDate`.
  - `prayerMarkReplaces`: marking FAJR false, then true, leaves one mark with true.
  - `logsFilteredByDateRange`.
  - `lockStateRoundTrip`: `unlocksUsed` and the active unlock survive.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*RepositoriesTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** with Room 2.6.1 through KSP, `exportSchema=true` into `app/schemas`, and DataStore Preferences with JSON-encoded values.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Local storage for plans, logs, books, skills and settings".

---

### Task 12: Alarms, notifications and reliability

**Files:**
- Create: `alarm/AlarmScheduler.kt`, `alarm/AlarmReceiver.kt`, `alarm/SystemEventsReceiver.kt`, `alarm/Notifications.kt`
- Modify: `AndroidManifest.xml` (receivers), `DailyLifeApp.kt` (create channels, reschedule on start)
- Test: `app/src/test/java/app/dailylife/alarm/AlarmSchedulerTest.kt`

**Interfaces:**
- Consumes: `AlarmPlanner.plan`, `PrayerSchedule.day`, `SettingsStore`.
- Produces:
  - `class AlarmScheduler(context, container) { suspend fun rescheduleAll() }`. It cancels all fixed request codes, then sets each `PlannedAlarm`.
  - Channels: `prayer` (high), `limit` (alarm sound, high), `bedtime` (high), `warning` (default).
  - `Notifications.prayer(slot, isReminder)`, `Notifications.bedtime()`, `Notifications.lockOffWarning()`.

- [ ] **Step 1: Write the failing tests** with Robolectric and `ShadowAlarmManager`. The clock is fixed at 2027-03-20T13:00 Europe/London, and the place is Leeds.
  - `schedulesPlannerAlarmsExactly`: the scheduled alarms equal the plan's 7 `(requestCode, triggerAtMillis)` pairs and use `setExactAndAllowWhileIdle`.
  - `prayerStartPostsNotification`: delivering the AlarmReceiver intent for 113 posts a notification on `prayer` whose title is the "Maghrib & Isha" string. The receiver then calls `rescheduleAll`.
  - `bootCompletedReschedulesAllAlarms`: `SystemEventsReceiver` with `ACTION_BOOT_COMPLETED` leaves 7 alarms set.
  - `timeZoneChangeReschedules`: the same holds for `ACTION_TIMEZONE_CHANGED` and `ACTION_TIME_CHANGED`.
  - `bedtimeWarnsWhenLockServiceOff`: when the service is disabled and the lock is enabled, the Bedtime alarm also posts `lockOffWarning` and logs a `LockOffEvent`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*AlarmSchedulerTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Prayer and bedtime alarms use `setExactAndAllowWhileIdle(RTC_WAKEUP, …)`. The time-limit end uses `setAlarmClock`, so it is loud and visible.
  - `SystemEventsReceiver` handles `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` and `TIMEZONE_CHANGED`, all through `goAsync()`.
  - Check whether the lock service is enabled with `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` containing the service component (Task 16 names it `app.dailylife/.lock.LockService`).
  - The Bedtime notification uses a full-screen intent to `MainActivity` with extra `route=reading` (Task 17).
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Exact prayer, bedtime and time-limit alarms that survive reboot".

---

### Task 13: First-run setup wizard

**Subframe pages:** 1a `556d7204-ee9d-46e4-9c73-7ff4acb62ed9`, 1b `703cbdf0-656e-4907-b5f1-c9ce17cb36d4`, 1c `ab869230-3def-4f90-8f90-de1649010382`, 1d `b3932e97-6648-49cd-bbaa-4c2ff81d0be7`, 1e `4fd403a5-b7b8-452e-9377-41f6609c5916`.

**Files:**
- Create: `setup/SetupViewModel.kt`, `setup/SetupScreens.kt` (the 5 steps), `setup/LocationFinder.kt`, `setup/InstalledApps.kt`, `setup/PermissionGuide.kt` (reused by Help)
- Modify: `ui/nav/AppNav.kt` (start at `SETUP` when `!setupDone`)
- Test: `app/src/test/java/app/dailylife/setup/SetupFlowTest.kt`

**Interfaces:**
- Consumes: `SettingsStore`, `PlanRepository.seedIfEmpty`, `Templates.weekAssignment`, `AlarmScheduler.rescheduleAll`.
- Produces:
  - `interface LocationFinder { suspend fun current(): Place?; suspend fun search(text: String): Place? }`. The real version uses `LocationManagerCompat.getCurrentLocation` with coarse location, and `Geocoder` for the city name and typed search.
  - `fun lockableApps(pm: PackageManager): List<AppEntry>` with `data class AppEntry(val pkg: String, val label: String)`. These are launcher apps minus browsers (`ACTION_VIEW http://` handlers), this app and `com.android.settings`, sorted by label.
  - `@Composable fun PermissionGuide(onDone: () -> Unit)`.

- [ ] **Step 1: Write the failing tests.** Use a fake `LocationFinder` that returns Leeds 53.8008/−1.5491 for `current()` and null for the search "Xyzzy".
  - `fullFlowSavesEverything`:
    - Choose Arabic, then accept Leeds, then Student, then keep 23:00/06:00 and YouTube, then "Do this later".
    - Settings then have `lang=AR`, `place.name="Leeds"`, `week[SAT]==WEEKEND` and `setupDone=true`.
    - Today is shown.
  - `previewShowsPrayerTimes`: the location step shows three times. Fajr's text matches `PrayerSchedule.day(today)` formatted as HH:mm.
  - `unknownTypedCityStaysOnStep`: typing "Xyzzy" shows the "couldn't find that city" string, and Next stays disabled.
  - `noLocationPermissionFallsBackToTyping`: when `current()` returns null, the search field shows.
  - `browsersNotOffered`: with a fake package list containing Chrome as a browser, `lockableApps` excludes Chrome and includes YouTube.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*SetupFlowTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** the five steps exactly as the Subframe pages show: one question per screen, a progress indicator, and a back button from step 2 onwards.
  - The permissions step (1e) has these rows, each with a ✓ when it is granted:
    1. Reminders: requests `POST_NOTIFICATIONS`.
    2. "Let the app lock apps": a numbered picture guide, then `Settings.ACTION_ACCESSIBILITY_SETTINGS`.
    3. "Keep running in the background": `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` for this package. Then, only when `Build.MANUFACTURER` is `"samsung"`, show the guide card: Settings › Battery › Background usage limits › Never sleeping apps › add Daily Life.
  - The step re-checks every row on `ON_RESUME`.
  - "Do this later" finishes setup, and Today shows a banner until all three are granted.
  - Finishing calls `seedIfEmpty()` and `rescheduleAll()`.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Five-step setup with location, day choice, apps and permission guide".

---

### Task 14: Today screen

**Subframe page:** `683360d2-86bf-4850-bdf7-adba6e42aa55`

**Files:**
- Create: `today/TodayViewModel.kt`, `today/TodayScreen.kt`, `today/BlockSheet.kt` (tap a block), `today/AddBlockSheet.kt`
- Test: `app/src/test/java/app/dailylife/today/TodayScreenTest.kt`

**Interfaces:**
- Consumes: `DayPlanner.blocksFor/timeline`, `PrayerSchedule.day/next/isWithinSlot`, `PlanRepository`, `LogRepository.markPrayer/saveChallenge`, `ChallengePicker.forDate`, `AppContainer.clock`.
- Produces: `data class TodayUi(val next: NextPrayer, val placeName: String, val items: List<TimelineItem>, val done: Set<String>, val prayed: Map<PrayerSlot, Boolean>, val challenge: ChallengeIdea?, val challengeDone: Boolean, val now: ZonedDateTime, val bedtime: LocalTime, val warnings: List<Warning>)`, with `enum class Warning { LOCK_OFF, PERMISSIONS_MISSING }`.

- [ ] **Step 1: Write the failing tests.** Use a fixed clock at 2027-03-20T13:42, Leeds, the Student week and fake repositories.
  - `headerCountsDownToMaghrib`: shows "Maghrib & Isha", "18:41" and a countdown starting "4:5".
  - `itemsInTimelineOrder`: the node texts appear in Task 4's `studentTimelineMarch` order, the "Now" marker sits between DHUHR_ASR and READING, and the footer reads "Day ends · 23:00".
  - `tapPrayerInsideSlotMarksOnTime`: tapping Dhuhr & Asr at 13:42 saves `PrayerMark(…, onTime=true)`.
  - `tapPrayerAfterSlotAsks`: at 19:00, tapping Dhuhr & Asr shows "Did you pray it on time?". Choosing "No" saves `onTime=false`.
  - `checkBlockTogglesDone`.
  - `challengeCardAnotherIdea`: the "Another idea" button shows `forDate(d, ∅, 1).en`.
  - `addBlockOnlyToday`: adding "Visit grandma" at 16:00 for 60 minutes with "Only today" saves an override for today that contains the template blocks plus the new one.
  - `lockOffBannerShown`: with `Warning.LOCK_OFF` the banner text and an "Open settings" button show.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*TodayScreenTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** to match the page. The rail is vertical; prayers are distinct anchors; each block has an icon, time and check circle; the time-limit chip shows "N min".
  - The Daily challenge card sits at the "Now" position until done, then shrinks to a done row.
  - The EN/عربي toggle in the header calls `setAppLanguage`.
  - The countdown ticks once a second while the screen is visible.
  - The block sheet has: Start time limit (only if the block has a limit, handled in Task 15), Mark done, Edit for today, and Remove for today.
  - The add sheet has: kind or custom name; clock time, or after a prayer plus minutes; duration; a time-limit toggle; and "Only today" or "Every {template} day".
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Today timeline around the three prayers".

---

### Task 15: Time limit and Time's up

**Subframe page:** 3c `0fec96e2-c0c8-4160-81f4-549dabdce661`

**Files:**
- Create: `limit/TimeLimitController.kt`, `limit/TimeUpActivity.kt`, `limit/TimeUpScreen.kt`
- Modify: `today/BlockSheet.kt` (Start button), `alarm/AlarmReceiver.kt` (TimeLimitEnd launches `TimeUpActivity`), manifest (activity with `showWhenLocked`, `turnScreenOn`)
- Test: `app/src/test/java/app/dailylife/limit/TimeLimitTest.kt`

**Interfaces:**
- Consumes: `TimeLimitSession`, `SettingsStore.activeLimit`, `LogRepository.addLimit`, `AlarmScheduler.rescheduleAll`.
- Produces: `class TimeLimitController(container) { suspend fun start(block: Block); suspend fun extend(); suspend fun stop() }`. Starting posts an ongoing countdown notification (`setUsesChronometer`, `setChronometerCountDown(true)`).

- [ ] **Step 1: Write the failing tests.**
  - `startStoresSessionAndSchedulesEnd`: `ShadowAlarmManager` has request code 130 at `startedAt + 120 min`.
  - `timeUpOffersOneExtension`: the screen shows "15 more minutes". After tapping it, it is gone on the next Time's up, and the alarm is moved to +15.
  - `stopLogsRecordAndClearsSession`: tapping Stop logs a `TimeLimitRecord` with overtime, and `activeLimit` becomes null.
  - `alarmSoundUsesAlarmStream`: the player's audio attributes are `USAGE_ALARM`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*limit*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** `TimeUpActivity` loops the default alarm ringtone, with `USAGE_ALARM`, until Stop or extend, and vibrates. It copies the layout and words from page 3c.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Time limit with loud time's-up and one extension".

---

### Task 16: App lock: accessibility service, block screen and unlock

**Subframe pages:** 3a `e0d8b72c-4fb3-4af2-89f2-14766c4f39f7`, 3b `4788b2c1-b89a-4bbf-9733-1dce16056d77`

**Files:**
- Create: `lock/LockService.kt`, `lock/BlockActivity.kt`, `lock/BlockScreen.kt`, `lock/UnlockScreen.kt`, `res/xml/lock_service.xml`
- Modify: manifest. Declare the service with `BIND_ACCESSIBILITY_SERVICE`, plus the `BlockActivity` with `excludeFromRecents`, `launchMode="singleTask"`, `taskAffinity=""`, and a dark theme.
- Test: `app/src/test/java/app/dailylife/lock/LockTest.kt`

**Interfaces:**
- Consumes: `NightLock.*`, `SettingsStore.lockState/updateLock`, `LibraryRepository.currentBook`.
- Produces: the service component `app.dailylife/.lock.LockService`, and `BlockActivity` with extras `pkg` and `label`.

- [ ] **Step 1: Write the failing tests.** Use Robolectric with a fixed clock.
  - `youtubeAtNightStartsBlockActivity`: a `TYPE_WINDOW_STATE_CHANGED` event for `yt` at 23:30 makes the next started activity `BlockActivity` with `pkg=yt`.
  - `otherAppIgnored`, and `daytimeIgnored`.
  - `blockScreenShowsBookAndReadInstead`: it shows the current book title. "Read instead" opens `MainActivity` with `route=reading`.
  - `unlockButtonWaitsSixtySeconds`: after "I still want to open it", the submit button is disabled at +59s and enabled at +60s (advance the fake clock).
  - `correctSentenceUnlocksAndFinishes`: the state has an active unlock and the activity finishes.
  - `leavingBlockActivityCancelsWait`: `onStop` during the wait calls `cancelWait`.
  - `noUnlocksLeftHidesUnlockOption`: `Block(0)` shows the "Locked until 06:00" text and no unlock button.
  - `expiryRelocks`: when the unlock expires while `yt` is still the foreground app, the service starts `BlockActivity` again.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*LockTest'`. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `lock_service.xml`: `typeWindowStateChanged`, `canRetrieveWindowContent=false`, `notificationTimeout=100`, plus a description string that explains in plain words why it is needed.
  - The service reads settings and lock state into memory through Flows. On each event it calls `NightLock.decide`. On `Block` it starts `BlockActivity` with `FLAG_ACTIVITY_NEW_TASK`. While an unlock is active, it posts a delayed check at `until`.
  - Plan call: the block screen is an Activity started by the accessibility service, which Android allows from the background. This means no "display over other apps" permission and one fewer setup step.
    - Fallback: if the S22 test in Task 20 shows it is unreliable, show the same Compose content in a `TYPE_ACCESSIBILITY_OVERLAY` window from the service. That also needs no extra permission.
  - Copy, layout and the breathing ring come from pages 3a and 3b. The unlock screen shows `NightLock.sentence(label, lang)` above the text field and "{n} unlock left tonight".
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Night app lock with calm block screen and deliberate unlock".

---

### Task 17: Night reading and books

**Subframe page:** 3d `a456193d-412f-4b5b-a5c0-bff999e07c06`

**Files:**
- Create: `reading/ReadingViewModel.kt`, `reading/NightReadingScreen.kt`, `reading/BookSheet.kt` (add or change book)
- Modify: `MainActivity.kt` (handle `route=reading`; open reading automatically once per night)
- Test: `app/src/test/java/app/dailylife/reading/NightReadingTest.kt`

**Interfaces:**
- Consumes: `LibraryRepository`, `LogRepository.addReading`, `NightLock.inWindow/nightKey`, `SettingsStore`.
- Produces: the `READING` route; `SettingsStore` key `readingShownNight: LocalDate?`.

- [ ] **Step 1: Write the failing tests.**
  - `showsCurrentBookAndPage`: with "The Alchemist" at page 112 of 208, the screen shows the title and "112 / 208".
  - `saveLogsPagesAndMinutes`: stepping +6 pages and running the timer for 20 minutes of fake time, then tapping "Save & sleep well", saves `ReadingEntry(pages=6, minutes=20)`. The book moves to page 118 and the activity finishes (`finishAffinity`).
  - `noBookShowsAddBook`: with no book, the screen shows "Add the book you're reading", and saving the sheet sets it as current.
  - `opensByItselfOncePerNight`: launching `MainActivity` at 23:10 lands on reading. Launching it again the same night lands on Today. At 14:00 it lands on Today.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*NightReadingTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** to match page 3d, with the night palette. The page stepper uses −/+ and allows typing a page number.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Night reading mode that opens at bedtime".

---

### Task 18: Grow: Daily challenge and My Skills

**Subframe page:** 4 `9b31a139-3f43-4888-8956-368d5c941bb5`

**Files:**
- Create: `grow/GrowViewModel.kt`, `grow/GrowScreen.kt`, `grow/SkillScreen.kt`, `grow/AddSkillSheet.kt`, `grow/ChallengeHistory.kt`
- Test: `app/src/test/java/app/dailylife/grow/GrowTest.kt`

**Interfaces:**
- Consumes: `ChallengePicker`, `ChallengeIdeas`, `Skill`, `LibraryRepository.skills/saveSkill`, `LogRepository.saveChallenge/addPractice/logs`.

- [ ] **Step 1: Write the failing tests.**
  - `challengeStartRunsFifteenMinutes`: "Start · 15 min" shows a 15:00 countdown. "Done" opens a note field, and saving stores `ChallengeEntry(done=true, note=…)`.
  - `ownChallenge`: "Write my own" saves the typed text with `ideaId=null`.
  - `skillPathShowsNextStep`: for a Cooking skill with 3 of 4 steps done, the 4th step is highlighted with a "Practise" button.
  - `practiseLogsAndCanComplete`: Practise asks for minutes and a note, and logs a `PracticeEntry`. "Step finished" calls `complete`.
  - `useStepAsChallenge`: on a skill step, "Use as today's challenge" saves `ChallengeEntry(skillStepId=…)` for today.
  - `addSkillWithSteps`: a name plus 3 typed steps produces a skill with `progress() == 0 to 3`.
  - `historyListsPastChallenges`: the history shows the newest first and is capped at the last 60 days. That cap is an anti-goal guard against endless lists.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*GrowTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** to match page 4. The skill path uses Duolingo-style nodes: done steps filled, the next step highlighted.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Grow tab with Daily challenge and skill paths".

---

### Task 19: Me: progress and settings

**Subframe page:** 5 `685db66a-c3d3-4428-8664-8d7ead954301`

**Files:**
- Create: `me/MeViewModel.kt`, `me/MeScreen.kt`, `me/HeatMap.kt`, `me/settings/PrayerSettingsScreen.kt`, `me/settings/DaysScreen.kt`, `me/settings/LockSettingsScreen.kt`, `me/settings/LanguageScreen.kt`, `me/settings/HelpScreen.kt`
- Test: `app/src/test/java/app/dailylife/me/MeTest.kt`

**Interfaces:**
- Consumes: `Stats.week/month/streak`, `LogRepository.logs`, `SettingsStore`, `PlanRepository.saveTemplate`, `lockableApps`, `PermissionGuide`, `LocationFinder`, `AlarmScheduler.rescheduleAll`.

- [ ] **Step 1: Write the failing tests.**
  - `weekCards`: with 19 on-time marks this week, limits of 250/300 minutes and 86 pages, the cards show "19/21", "4h 10m of 5h" and "86".
  - `heatMapFilter`: choosing the Reading chip shows October's cells with the Task 8 levels, and the legend is visible.
  - `streakShownPerHabit`: a 3-day reading streak shows "3" on the Reading chip's streak count.
  - `lockOffShownWhenItHappened`: with 1 `LockOffEvent` this week, a line reads "App lock was off once this week". With 0 events the line is hidden.
  - `nudgeChangesTimeAndReschedules`: Maghrib & Isha +2 saves `nudges`, the displayed time moves by 2 minutes, and `rescheduleAll` is called.
  - `nudgeStopsAtThirty`.
  - `reminderOptions`: there are exactly 0/5/10/15/20/30. Choosing 0 removes the reminder alarms.
  - `daysScreenAssignsTemplate`: setting Friday to WEEKEND updates `week`.
  - `lockSettings`: changing bedtime to 22:30 and adding TikTok updates `lock`.
  - `helpExplainsApkInstall`: Help shows the "Install updates" section and a button that reopens `PermissionGuide`.
- [ ] **Step 2: Run** `./gradlew :app:testDebugUnitTest --tests '*MeTest'`. Expected: FAIL.
- [ ] **Step 3: Implement** to match page 5, with the settings list: Prayer times & city, My days, Night lock, Language, Help & setup guide.
  - Prayer times & city: change city with GPS or by typing; today's three times; a −/+ nudge per slot; reminder minutes.
  - My days: a weekday → template picker; editing a template's blocks reuses `AddBlockSheet`.
  - Help: the permission guide; how to install a new APK (download it, allow "Install unknown apps" for the browser or Files app, open it, and data is kept); and why the app needs each permission.
- [ ] **Step 4: Run** the tests. Expected: PASS.
- [ ] **Step 5: Commit** with the message "Me tab with weekly progress, heat-map and settings".

---

### Task 20: Leeds verification, signed release and phone check

**Files:**
- Create: `docs/leeds-prayer-check.md`
- Modify: `.github/workflows/android.yml` (release job), `app/build.gradle.kts` (release signing from env vars)
- Possibly modify: the Task 2 reference test (only if the default high-latitude rule changes, see Step 2)

**Interfaces:**
- Produces: tags `v*` build a signed `daily-life-<version>.apk` and attach it to a GitHub Release.

- [ ] **Step 1: Compare with Leeds.**
  - Get a Leeds timetable from a Sistani-following centre. Sayed may supply one; otherwise search for one.
  - Write the centre's times for 20 Mar, 21 Jun, 30 Oct and 21 Dec next to the app's times in `docs/leeds-prayer-check.md`.
  - **Pass:** every Fajr, Dhuhr and Maghrib start is within 2 minutes.
- [ ] **Step 2: If June fails but other dates pass,** try `ONE_SEVENTH` and `NIGHT_MIDDLE`. Keep whichever matches, change `AppSettings.highLat`'s default, and add that rule's June row to the Task 2 test. If no rule matches, record the difference per slot, set it as default nudges for Leeds, and ask Sayed before shipping.
- [ ] **Step 3: Release signing.**
  - Generate a keystore once with `keytool -genkeypair -v -keystore release.jks -alias dailylife -keyalg RSA -keysize 2048 -validity 10000`. Never commit it.
  - Store it as repo secrets with `gh secret set`: `KEYSTORE_B64` (base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Tell Sayed to keep a copy of the `.jks` file and its passwords, because every future update must be signed with the same key.
  - The workflow decodes the keystore on tag push, runs `:app:assembleRelease` with R8 enabled, and uploads the APK with `softprops/action-gh-release@v2`.
- [ ] **Step 4: Verify** with `git tag v0.1.0 && git push origin v0.1.0`, then `gh run watch`. Expected: the run succeeds and the release has one `.apk` asset.
- [ ] **Step 5: Phone check on the Galaxy S22 Ultra** (Sayed does this; record the results in `docs/leeds-prayer-check.md`):
  1. Install the APK and finish setup in Arabic, then switch to English.
  2. Set a block 3 minutes ahead with a 2-minute limit, lock the phone, and confirm the Time's up alarm rings.
  3. Set bedtime 2 minutes ahead, open YouTube, and confirm the block screen. Try Home during the wait and confirm it restarts. Complete one unlock, then confirm a second is refused.
  4. Restart the phone and confirm the next prayer reminder still arrives.
  5. Leave the phone idle overnight and confirm the Fajr notification arrives on time.
- [ ] **Step 6: Commit** with the message "Leeds prayer-time check and signed release builds".
