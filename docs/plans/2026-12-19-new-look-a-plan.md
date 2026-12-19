# New look A Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the whole app the colourful "Samsung Health" look (direction A) and turn Today into a dashboard with the full timeline one tap away.

**Architecture:** New colour and shape tokens live in `ui/theme` (one area-colour map keyed by `BlockKind`/area). A few shared pieces (ring, icon circle, stat tile, hero card, card) live in a new `ui/components` package. Today's tile numbers and "Up next" are computed in `TodayViewModel` (pure functions, unit-tested); screens only draw them. The old Today timeline moves, unchanged in behaviour, to a new `today/full` route.

**Tech Stack:** Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01, Material 3), navigation-compose 2.8.5, Robolectric `@Config(sdk=[34])` + compose ui-test.

**Spec:** `docs/specs/2026-12-19-new-look-a-design.md` (binding). Mockups for exact values: Subframe project `4c532a5918d4`, pages Today `9abb2f04-c1b1-48fd-8e28-f36dad35a01a`, Grow `cf806d13-d8c7-4460-8d55-aff9608c3d0c`, Me `79359906-4a60-43ef-8671-5650b35c358e`. The Today mockup also shows a programme card, a lesson card and a Learn tab: **do not build those** (later projects).

## Global Constraints

- Background `#F2F3F7`; cards white radius 24 dp, rows 20 dp; card shadow ≈ 0,2,10 dp `#14161C` 5%; hero cards radius 28 dp with a shadow of their own colour (≈ 0,12,32, 25%).
- Ink `#14161C`; secondary `#6B7280`; muted `#9CA3AF`.
- Area colours (strong / tint): Prayer indigo `#4F46E5` / `#EDE9FE` (lighter `#A5B4FC`, `#E0E7FF`); Study & focus teal `#0D9488` / `#CCFBF1`; Gaming orange `#EA580C` / `#FFEDD5`; Reading pink `#DB2777` / `#FCE7F3`; Grow green `#16A34A` / `#DCFCE7`; others from cyan `#0891B2`, amber `#B45309`, slate `#4B5563` (tints: `#CFFAFE`, `#FEF3C7`, `#E5E7EB`).
- Primary button and selected tab: black `#14161C` pill, white text/icon. Secondary: tinted pill.
- Type: existing fonts. Screen titles Inter Tight 30 sp bold; card titles 18–20 sp bold; big numbers Inter Tight 26–44 sp bold; labels 13 sp semibold.
- Icons in round tinted circles 36–40 dp. Rings: track = tint, arc = strong, round caps.
- No hard-coded colours in screens: every colour comes from `ui/theme`.
- Night screens (`lock/BlockScreen.kt`, `lock/UnlockScreen.kt`, `reading/NightReadingScreen.kt`, `limit/TimeUpScreen.kt`) are not touched.
- No new dependencies, no schema change, no INTERNET permission, no change to prayer times, alarms, lock rules, limits or stored data.
- English and Arabic for every new string (`values/strings.xml` and `values-ar/strings.xml`), RTL mirrored.
- Keep the motion layer: `Modifier.tap`, PillSelector/PillGroup, `appearIn`, staggers, MessageHost/Undo, Lite mode, reduce motion.
- Do not build programmes, lessons, a Learn tab, onboarding questions or online content.
- Full check before every commit that ends a task: `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug` (all green). Existing tests may be moved or retargeted (e.g. Today timeline tests now run on Full day), never deleted for convenience.

## Review Focus

- A day with no blocks at all (EMPTY template) or no gaming/reading/study block: every tile shows 0 / dash / "No gaming planned", nothing crashes, no divide by zero.
- Late evening after the last item: "Up next" shows the "Day done" card with tomorrow's Fajr, not an empty list.
- Gaming used past the allowance: "0 min left" plus "+N over" in orange, never a negative number.
- Arabic: the dashboard, tiles and bottom bar mirror correctly and every new label has Arabic text.
- A block that starts after the day end (`afterDayEnd`) still counts in Focus planned, and the Full day timeline still shows it below the day-end line.

---

### Task 1: Theme tokens and shared components

**Files:**
- Modify: `app/src/main/java/app/dailylife/ui/theme/Color.kt`, `ui/theme/Elevation.kt`
- Create: `app/src/main/java/app/dailylife/ui/theme/Areas.kt`
- Create: `app/src/main/java/app/dailylife/ui/components/Ring.kt`, `IconCircle.kt`, `Cards.kt`, `StatTile.kt`, `Pills.kt`
- Modify: `app/src/main/java/app/dailylife/ui/nav/Icons.kt` (add Feather "target", "zap" or "flame", "settings" if missing)
- Test: `app/src/test/java/app/dailylife/ui/theme/AreasTest.kt`, `app/src/test/java/app/dailylife/ui/components/ComponentsTest.kt`

**Interfaces:**
- Produces:
  - Colours in `Color.kt`: `Canvas = #F2F3F7`, `Ink = #14161C`, `InkSecondary = #6B7280`, `InkMuted = #9CA3AF` (keep the old names compiling until Task 6 removes their last use).
  - `enum class Area(val strong: Color, val tint: Color) { PRAYER, FOCUS, GAMING, READING, GROW, CYAN, AMBER, SLATE }` in `Areas.kt`; `val PrayerLight = #A5B4FC`, `val PrayerPale = #E0E7FF`.
  - `fun BlockKind.area(): Area` — STUDY, WORK → FOCUS; GAMING → GAMING; READING, NIGHT_READING → READING; RUN, SHOWER, CLEANING → CYAN; COOKING, FREE_TIME, FRIENDS → AMBER; CENTRE, CUSTOM → SLATE (exhaustive `when`, no `else`).
  - `fun BlockKind.icon(): ImageVector` moved/kept in one place (reuse what TodayScreen uses today).
  - Shapes in `Elevation.kt`: `Corners.Card = 24.dp`, `Corners.RowA = 20.dp`, `Corners.HeroA = 28.dp`; `CardShapeA`, `RowShapeA`, `HeroShapeA`; `CardShadowA` (ink 5%) and `fun heroShadow(area: Area): ShadowSpec` (area colour 25%).
  - `@Composable fun ProgressRing(progress: Float, area: Area, size: Dp, stroke: Dp, modifier: Modifier = Modifier, track: Color = area.tint, arc: Color = area.strong, content: @Composable () -> Unit = {})` — progress clamped to 0..1.
  - `@Composable fun IconCircle(icon: ImageVector, area: Area, size: Dp = 40.dp, modifier: Modifier = Modifier)`
  - `@Composable fun AppCard(modifier: Modifier = Modifier, shape: Shape = CardShapeA, content: @Composable ColumnScope.() -> Unit)` (white, CardShadowA)
  - `@Composable fun HeroCard(area: Area, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit)` (area.strong fill, white content, heroShadow)
  - `@Composable fun StatTile(icon: ImageVector, area: Area, label: String, value: String, progress: Float?, modifier: Modifier = Modifier, extra: String? = null, extraColor: Color = InkSecondary, tag: String? = null)` — `progress == null` hides the bar.
  - `@Composable fun PrimaryPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null)` (black) and `SecondaryPill(text, area, onClick, …)` (tinted), both using `Modifier.tap`.

- [ ] **Step 1: Write the failing tests**

```kotlin
// AreasTest
@Test fun everyKindHasAnArea() { BlockKind.entries.forEach { it.area() } }
@Test fun mainAreasMatchTheSpec() {
    assertEquals(Area.FOCUS, BlockKind.STUDY.area()); assertEquals(Area.FOCUS, BlockKind.WORK.area())
    assertEquals(Area.GAMING, BlockKind.GAMING.area())
    assertEquals(Area.READING, BlockKind.NIGHT_READING.area())
    assertEquals(Color(0xFF4F46E5), Area.PRAYER.strong); assertEquals(Color(0xFFEDE9FE), Area.PRAYER.tint)
    assertEquals(Color(0xFF16A34A), Area.GROW.strong); assertEquals(Color(0xFFF2F3F7), Canvas)
}
// ComponentsTest (Robolectric + compose rule)
@Test fun ringClampsProgress()           // ProgressRing(1.7f) and (-0.2f) render; semantics progress = 1f / 0f (set ProgressBarRangeInfo)
@Test fun statTileWithoutProgressHasNoBar() // StatTile(progress = null, tag = "t") → no node tagged "t_bar"
@Test fun primaryPillClicks()
```

- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*AreasTest' --tests '*ComponentsTest'` — expect compile failure.
- [ ] **Step 3:** Implement the tokens and components above. Ring: `Canvas` + `drawArc` with `StrokeCap.Round`, starting at -90°, and `Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) }`. StatTile's bar node is tagged `"${tag}_bar"`.
- [ ] **Step 4:** Run the two test classes — PASS; then the full check.
- [ ] **Step 5:** Commit `New look A: area colours, shapes and shared components`.

---

### Task 2: Today dashboard numbers and Up next (view model)

**Files:**
- Create: `app/src/main/java/app/dailylife/today/Dashboard.kt` (pure functions)
- Modify: `app/src/main/java/app/dailylife/today/TodayViewModel.kt` (`DayData`, `TodayUi`, `compose`)
- Test: `app/src/test/java/app/dailylife/today/DashboardTest.kt` (plain JUnit, no Android)

**Interfaces:**
- Consumes: `TimelineItem`, `Block`, `Logs`, `TimeLimitRecord`, `ReadingEntry`, `PrayerDay`.
- Produces (in `Dashboard.kt`):
  - `data class Tiles(val prayersMarked: Int, val prayerSlots: Int, val focusDoneMin: Int, val focusPlannedMin: Int, val gamingUsedMin: Int, val gamingAllowanceMin: Int, val readingPagesToday: Int)` with derived `val gamingPlanned: Boolean get() = gamingAllowanceMin > 0`, `val gamingLeftMin: Int` (≥ 0), `val gamingOverMin: Int` (≥ 0).
  - `fun tilesFor(date: LocalDate, blocks: List<Block>, done: Set<String>, prayed: Map<PrayerSlot, Boolean>, prayerSlots: Int, limits: List<Pair<LocalDate, TimeLimitRecord>>, reading: List<ReadingEntry>): Tiles`
  - `sealed interface UpNext { data class Items(val items: List<TimelineItem>) : UpNext; data class DayDone(val tomorrowFajr: ZonedDateTime) : UpNext }`
  - `fun upNext(items: List<TimelineItem>, done: Set<String>, prayed: Map<PrayerSlot, Boolean>, now: ZonedDateTime, tomorrowFajr: ZonedDateTime, count: Int = 3): UpNext`
  - `const val READING_TARGET_PAGES = 20`
  - `TodayUi` gains `val tiles: Tiles` and `val upNext: UpNext` (tiles computed in `DayData`; upNext per tick in `compose`, using `d.tomorrow[PrayerSlot.FAJR].start`).

Rules (from the spec's calls):
- Prayers: `prayersMarked` = number of slots with any mark today (on time or late); `prayerSlots` = `PrayerSlot.entries.size` (3).
- Focus: planned = sum of `durationMinutes` of STUDY and WORK blocks (including `afterDayEnd`); done = same sum over those whose id is in `done`.
- Gaming: allowance = sum of `timeLimitMinutes` of today's blocks that have one; used = sum of `usedMinutes` of today's limit records (it already includes overtime). `gamingLeftMin = max(0, allowance - used)`, `gamingOverMin = max(0, used - allowance)`.
- Reading: sum of `pages` of today's `ReadingEntry`s.
- Up next: in time order, keep an item when it is not finished and not over. A Planned item is kept when its block id is not in `done` and `end > now` (so a started, not-done block stays; a past one drops off — it can still be ticked in Full day). A Prayer item is kept when its slot is not marked and `slot.end > now`. Take the first `count`. If none: `DayDone(tomorrowFajr)`.

- [ ] **Step 1: Write the failing tests** (`DashboardTest`, build blocks with `Block(id, kind, anchor = Anchor.Clock(...), durationMinutes = …)`):

```kotlin
@Test fun emptyDayIsAllZero()            // blocks = [], no logs → Tiles(0,3,0,0,0,0,0), gamingPlanned false
@Test fun prayersCountLateMarksToo()     // prayed = {FAJR:true, DHUHR_ASR:false} → prayersMarked 2
@Test fun focusSumsStudyAndWorkIncludingAfterDayEnd() // STUDY 60 done, WORK 90 not done, READING 30 done → done 60, planned 150
@Test fun gamingLeftAndOver()            // GAMING limit 60; records used 45+0 → left 15, over 0; used 50+20 → left 0, over 10
@Test fun gamingRecordsFromOtherDaysIgnored()
@Test fun readingSumsTodaysPagesOnly()   // today 12 + 8, yesterday 30 → 20
@Test fun upNextTakesNextThreeNotDone()  // 5 future items, 1st done → items 2,3,4
@Test fun upNextKeepsAStartedBlockThatIsNotDone()
@Test fun upNextSkipsMarkedAndPastPrayers()
@Test fun upNextAfterLastItemIsDayDoneWithTomorrowsFajr()
```

- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*DashboardTest'` — compile failure.
- [ ] **Step 3:** Implement `Dashboard.kt`; wire `tiles` into `DayData` (from the logs already loaded) and `upNext` into `compose`.
- [ ] **Step 4:** Run `DashboardTest` — PASS; full check (existing Today tests still green, nothing in the screen changed yet).
- [ ] **Step 5:** Commit `Today: dashboard tile numbers and Up next`.

---

### Task 3: Today dashboard screen and Full day route

**Files:**
- Modify: `app/src/main/java/app/dailylife/today/TodayScreen.kt` (becomes the dashboard)
- Create: `app/src/main/java/app/dailylife/today/FullDayScreen.kt` (the existing timeline, Now line, day end, Add block, sheets — moved out of TodayScreen and restyled)
- Modify: `app/src/main/java/app/dailylife/ui/nav/AppNav.kt` (`Routes.TODAY_FULL = "today/full"`, composable sharing the same `TodayViewModel` instance as Today)
- Modify: `app/src/main/res/values/strings.xml`, `values-ar/strings.xml`
- Test: `app/src/test/java/app/dailylife/today/TodayScreenTest.kt`, `app/src/test/java/app/dailylife/today/FullDayTest.kt`, `app/src/test/java/app/dailylife/ui/nav/AppNavTest.kt`

**Interfaces:**
- Consumes: Task 1 components and `Area`; Task 2 `TodayUi.tiles`, `TodayUi.upNext`, `READING_TARGET_PAGES`.
- Produces: `Routes.TODAY_FULL`; `@Composable fun FullDayScreen(vm: TodayViewModel, onBack: () -> Unit)`; `TodayScreen` gains `onOpenFullDay: () -> Unit`. Test tags: `today_hero`, `tile_prayers`, `tile_focus`, `tile_gaming`, `tile_reading`, `up_next`, `day_done`, `full_day_link`, `full_day`. Existing tags `block_<id>`, prayer tags and sheet tags keep their names on the Full day screen.

Layout (spec "Today (dashboard)"): greeting by hour — 04:00–11:59 morning, 12:00–17:59 afternoon, else evening (`today_greeting_morning/afternoon/evening`) + date + EN/عربي switch; warnings; indigo `HeroCard` with "Next prayer · <slot>", countdown, "at HH:MM in <place>", `ProgressRing(ui.progress)`; 2×2 `StatTile`s (Prayers `n / 3`; Focus `done min` bar done/planned capped at 1, `null` bar when planned is 0; Gaming `N min left` / `0 min left` + `+N over` in `Area.GAMING.strong` / "No gaming planned" with no bar; Reading `pages` bar pages/20 capped at 1); green challenge card (existing ChallengeSession actions); "Up next" rows (IconCircle by area, title, time · duration, existing done circle: blocks → `toggleDone`, prayers → `onPrayerTap`) with "Full day" link; or the "Day done" card with "Tomorrow's Fajr at HH:MM". The `padding(top = Spacing.Section)` contract checked by `SectionSpacingTest` must still hold in `TodayScreen.kt`.

- [ ] **Step 1: Write/move the failing tests**
  - Move the timeline tests in `TodayScreenTest` (`itemsInTimelineOrder`, `checkBlockTogglesDone`, `everyDayBlockAlsoShowsTodayWhenTodayHasAnOverride`, add/edit block, prayer-tap tests that tap timeline rows) into `FullDayTest`, opening Full day first; assertions unchanged.
  - New in `TodayScreenTest`:

```kotlin
@Test fun dashboardShowsHeroAndFourTiles()      // today_hero, tile_prayers/focus/gaming/reading displayed
@Test fun prayersTileCountsMarks()               // mark Fajr → tile_prayers has text "1 / 3"
@Test fun upNextShowsAtMostThreeRows()
@Test fun upNextDoneCircleTogglesBlock()         // tap → block in done (same check as before)
@Test fun eveningShowsDayDone()                  // EveningTodayTestApp after last item → day_done visible
@Test fun fullDayLinkOpensTimelineAndBackReturns() // click full_day_link → full_day shown, bottom bar visible; pressBack → today_hero
```
  - `AppNavTest`: `fullDayKeepsTodayTabSelected()`.
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest --tests '*Today*' --tests '*FullDay*' --tests '*AppNavTest'` — new tests fail.
- [ ] **Step 3:** Build `FullDayScreen` from the current timeline code (restyled: white `AppCard` rows with `IconCircle`, prayer rows indigo, black "Add block" pill) and the dashboard; add the route; Today tab stays selected on `today/full` (`current.startsWith("today")`). Add EN+AR strings.
- [ ] **Step 4:** Run those tests — PASS; full check.
- [ ] **Step 5:** Commit `Today: dashboard and Full day`.

---

### Task 4: Grow restyle

**Files:**
- Modify: `app/src/main/java/app/dailylife/grow/GrowScreen.kt`, `grow/ChallengeHistory.kt`
- Test: existing `app/src/test/java/app/dailylife/grow/*` stay green; add `GrowLookTest.kt`

**Interfaces:**
- Consumes: Task 1 `HeroCard(Area.GROW)`, `ProgressRing`, `AppCard`, `PrimaryPill`, `IconCircle`.

Layout (spec "Grow"): title + subtitle; green hero challenge card with white "Start" pill, translucent "Another idea" pill, "N this month" chip; "My skills" header with black "+ Add" pill; each skill a white card with `ProgressRing` (colour `Area.GROW`), name, "Next: …", "done/total" in green; past challenges as rows with a green tick `IconCircle` and the note. Keep `spacedBy(Spacing.Section)` and every existing tag/action.

- [ ] **Step 1:** Write `GrowLookTest`: `skillCardShowsDoneOverTotal()` (skill with 2 of 5 steps → text "2/5"), `pastChallengeRowShowsNote()`.
- [ ] **Step 2:** Run `--tests '*grow*'` — new tests fail.
- [ ] **Step 3:** Restyle.
- [ ] **Step 4:** Run `--tests '*grow*'` — PASS; full check.
- [ ] **Step 5:** Commit `Grow: new look`.

---

### Task 5: Me restyle

**Files:**
- Modify: `app/src/main/java/app/dailylife/me/MeScreen.kt`, `me/HeatMap.kt`, `me/MeViewModel.kt` (only if the last-week line is added)
- Test: existing `app/src/test/java/app/dailylife/me/*` green; add cases to the existing Me test class

**Interfaces:**
- Consumes: Task 1 components; `Area` for the heat-map scale (Prayers → PRAYER, Gaming → GAMING, Reading → READING).
- Produces (optional): `MeUi.prayersOnTimeLastWeek: Int?` — computed from logs the view model already loads if the range can be widened by 7 days read-only; otherwise leave it out and omit the line. No schema change.

Layout (spec "Me"): title + week range; streak chip (orange flame); indigo hero "Prayers on time n / m" with ring and "vs last week" line when available; Gaming and Reading `StatTile`s; month grid `AppCard` with the sliding pill selector and rounded squares in the selected habit's area scale (empty = `Area.x.tint` at low alpha, levels up to `strong`); Settings `AppCard` with an `IconCircle` per row and chevrons. Keep `spacedBy(Spacing.Section)`.

- [ ] **Step 1:** Tests: `heroShowsOnTimeCount()`; `heatMapUsesSelectedHabitColour()` (check a cell's semantics/tag carries the area name, e.g. tag `heat_GAMING_3`); if built, `lastWeekLineShowsWhenThereIsData()` and `lastWeekLineHiddenWithoutData()`.
- [ ] **Step 2:** Run `--tests '*me*'` — new tests fail.
- [ ] **Step 3:** Restyle (and the optional field).
- [ ] **Step 4:** Run — PASS; full check.
- [ ] **Step 5:** Commit `Me: new look`.

---

### Task 6: Bottom bar and every other screen

**Files:**
- Modify: `ui/nav/AppNav.kt` (BottomBar), `ui/nav/Icons.kt`, `ui/theme/Theme.kt` (Material colour scheme → Canvas/Ink/white), `ui/EmptyState.kt`, `me/settings/*.kt`, `setup/SetupScreens.kt`, `setup/PermissionGuide.kt`, `today/AddBlockSheet.kt`, `today/BlockSheet.kt`, `grow/SkillScreen.kt`, `grow/AddSkillSheet.kt`, `reading/BookSheet.kt`, `ui/theme/Color.kt` (remove old colour names no longer used outside night screens)
- Test: `app/src/test/java/app/dailylife/ui/nav/AppNavTest.kt`, new `app/src/test/java/app/dailylife/ui/NoHardCodedColoursTest.kt`

**Interfaces:**
- Consumes: Task 1 tokens and components.

Bottom bar: Today (`FeatherHome`), Grow (`FeatherTarget`), Me (`FeatherUser`); selected = black pill, white icon, bold label; others `InkMuted`; sliding pill kept. Other screens: Canvas background, white cards 24/20 dp, black primary pill, tinted secondary pills, area colours and icon circles (sheets for a block use that block's area). Night screens untouched.

- [ ] **Step 1:** Tests:

```kotlin
// AppNavTest
@Test fun tabsAreTodayGrowMe()                 // existing showsThreeTabs keeps passing
@Test fun selectedTabIsBlackPill()             // selected tab node has tag "tab_today_selected" (or a semantics flag set by the pill)
// NoHardCodedColoursTest — scans app/src/main/java/app/dailylife except ui/theme and the four night screens
@Test fun screensUseThemeColoursOnly()         // no "Color(0x" in those files
```
- [ ] **Step 2:** Run `--tests '*AppNavTest' --tests '*NoHardCodedColoursTest'` — fail.
- [ ] **Step 3:** Restyle bottom bar and the screens listed; move any stray colour literals into `ui/theme`.
- [ ] **Step 4:** Run the full check plus `:app:assembleRelease` — all green.
- [ ] **Step 5:** Commit `New look A: bottom bar and remaining screens`.
