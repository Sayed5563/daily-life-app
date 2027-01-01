package app.dailylife.run

import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunRecord
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.train.Move
import app.dailylife.core.train.Felt
import app.dailylife.core.train.LiveWorkout
import app.dailylife.core.train.Phase
import app.dailylife.core.train.Place
import app.dailylife.core.train.Slot
import app.dailylife.core.train.TrainCue
import app.dailylife.core.train.TrainLog
import app.dailylife.core.train.Workout
import app.dailylife.eventually
import app.dailylife.me.settings.FeatureSwitch
import app.dailylife.pageRule
import app.dailylife.stopForTest
import app.dailylife.tap
import app.dailylife.today.TodayTestApp
import app.dailylife.ui.inLanguage
import app.dailylife.ui.theme.DailyLifeTheme
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

/** Today is Saturday 20 March 2027. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h2600dp", application = TodayTestApp::class)
class TrainScreenTest {
    @get:Rule
    val rule = pageRule()

    private enum class On { ROW, HOME, WORKOUT, LOG, HOW }

    private val app get() = ApplicationProvider.getApplicationContext<DailyLifeApp>()
    private val repo get() = app.container.runs
    private val training get() = app.container.training
    private val vm by lazy { RunViewModel(repo, app.container.live, app.container.settings, app.container.clock, training = training) }
    private var page by mutableStateOf(On.HOME)
    private var how = Move.PUSH

    @After fun tearDown() { vm.stopForTest(); training.clear(); training.flush(); app.container.db.close() }

    private fun show(on: On, lang: Lang = Lang.EN) {
        page = on
        rule.setContent {
            DailyLifeTheme(lang) {
                when (page) {
                    On.ROW -> RunRow(vm, {}) { page = On.HOME }
                    On.HOME -> RunScreen(vm, {}, {}, { page = On.LOG }, {}, onWorkout = { page = On.WORKOUT }, onHow = { how = it; page = On.HOW })
                    On.HOW -> HowScreen(how) { page = On.HOME }
                    On.WORKOUT -> TrainLiveScreen(vm, { page = On.HOME }) { page = On.HOME }
                    On.LOG -> RunLogScreen(vm) { page = On.HOME }
                }
            }
        }
    }

    private fun give() = runBlocking { repo.add(MadeUpRuns.oldCopy("[]", MadeUpRuns.plan, 0)) }
    private fun choices() = runBlocking { repo.state.first().choices.train }
    private suspend fun empty() = withContext(Dispatchers.IO) { app.container.db.clearAllTables() }
    private fun runs() = runBlocking { repo.runs.first() }
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun until(ok: () -> Boolean) = rule.eventually { ok() }
    private fun there(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = until { there(tag) }
    private fun says(tag: String, text: String) = until { runCatching { node(tag).assertTextContains(text, substring = true) }.isSuccess }
    private fun tap(tag: String) { waitFor(tag); rule.onNodeWithTag(tag).tap() }
    private fun counts(text: String) = until { rule.onAllNodes(hasTestTag("train_count").and(hasContentDescription(text, substring = true)), true).fetchSemanticsNodes().isNotEmpty() }
    private fun now() = training.state.value!!.workout

    /** Everything up to the end, as if each part had been done. */
    private fun doItAll() { while (!training.state.value!!.ended) rule.runOnUiThread { training.next() } }

    @Test fun aWorkoutFromTheButtonToTheNextOne() {
        show(On.HOME)
        says("train_what", "Workout A")
        says("train_length", "2 rounds")
        tap("train_start")
        says("train_where", "Warm up")
        says("train_move", "March on the spot")
        repeat(4) { tap("train_go") }
        says("train_where", "Round 1 of 2 · 1 of 12")
        says("train_move", "Squat")
        counts("8 times")
        tap("train_did")
        says("train_move", "Push-up")
        says("train_tip", "one straight line")
        tap("train_easier")
        says("train_move", "Push-up on your knees")
        tap("train_did")
        says("train_where", "Rest")
        counts("1:1")
        says("train_move", "Next: Squat")
        doItAll()
        waitFor("train_finish")
        says("train_sets", "12 of 12")
        tap("train_good")
        waitFor("train_done_today")
        assertNull(training.state.value)
        val r = runs().single()
        assertEquals(RunKind.STRENGTH to Workout.A, r.kind to TrainLog.workout(r))
        assertEquals(3, r.effort)
        assertEquals(SavedPlace(0, 9), choices().places["SQUAT"])
        assertEquals(SavedPlace(0, 8), choices().places["PUSH"])
        says("train_what", "Workout B")
        // Monday has a hard run, and Wednesday the long one, so Tuesday is out too.
        says("train_when", "Thu 25 Mar")
        assertFalse(there("train_gym"))
        page = On.LOG
        until { rule.onAllNodes(androidx.compose.ui.test.hasText("Workout A"), true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aTapOnAnExerciseShowsHowAndWhatGoesWrong() {
        show(On.HOME)
        tap("train_how_PUSH")
        waitFor("train_body")
        says("train_how_tip", "one straight line")
        tap("train_slip_sag")
        says("train_how_tip", "the hips drop")
        tap("train_slow")
        tap("train_right")
        says("train_how_tip", "one straight line")
        tap("back")
        waitFor("train_list")
    }

    @Test fun theGymHasItsOwnWorkout() {
        show(On.HOME)
        says("train_what", "Workout A")
        tap("train_in_gym")
        says("train_what", "Gym workout")
        says("train_length", "3 rounds")
        tap("train_how_GYM_ROW")
        waitFor("train_body")
        says("train_works", "upper back")
        tap("back")
        tap("train_start")
        repeat(4) { tap("train_go") }
        says("train_move", "Row under the bar")
        tap("train_did")
        says("train_move", "feet on a bench")
        tap("train_did")
        counts("2:00")
        doItAll()
        tap("train_good")
        waitFor("train_done_today")
        assertEquals(Workout.GYM, TrainLog.workout(runs().single()))
        assertEquals(SavedPlace(1, 7), choices().places["GYM_ROW"])
        assertTrue(choices().gym)
        tap("train_at_home")
        says("train_what", "Workout A")
    }

    /** Every exercise has words, and something to see: a 3D body, or at least the drawn man. */
    @Test fun everyExerciseHasAPicture() {
        for (m in Move.entries) assertTrue(m.name, body(m) != null || film(m) != null)
    }

    @Config(sdk = [28])
    @Test fun anOldPhoneShowsTheDrawnMan() {
        show(On.HOW, Lang.AR)
        waitFor("train_picture")
        rule.onNodeWithTag("train_body").assertDoesNotExist()
    }

    @Test fun theGymCountsAndTicksOffThePlan() {
        give()
        show(On.HOME)
        waitFor("train_in_plan")
        assertFalse(there("run_strength"))
        tap("train_gym")
        waitFor("train_done_today")
        until { !there("train_in_plan") }
        val r = runs().single()
        assertTrue(TrainLog.gym(r))
        assertEquals("m1b", r.session)
        // A was not done yet.
        says("train_what", "Workout A")
        // The place in the running plan stays.
        assertEquals("m1a", runBlocking { repo.state.first() }.progress.next!!.key)
    }

    @Test fun aWorkoutTicksOffThePlanToo() {
        give()
        show(On.HOME)
        tap("train_start")
        waitFor("train_go")
        doItAll()
        tap("train_hard")
        waitFor("train_done_today")
        assertEquals("m1b", runs().single().session)
        assertEquals(SavedPlace(0, 8), choices().places["SQUAT"])
        assertEquals(SavedPlace(0, 30), choices().places["PLANK"])
    }

    @Test fun lessThanHalfDoesNotCount() {
        show(On.HOME)
        tap("train_start")
        repeat(4) { tap("train_go") }
        tap("train_did")
        tap("train_end")
        tap("train_end_yes")
        waitFor("train_too_short")
        assertFalse(there("train_good"))
        tap("train_go_on")
        says("train_move", "Push-up")
        tap("train_end")
        tap("train_end_yes")
        tap("train_leave")
        tap("train_leave_yes")
        says("train_what", "Workout A")
        assertTrue(runs().isEmpty())
        assertTrue(choices().places.isEmpty())
    }

    @Test fun withoutAPlaceForTheTowel() {
        show(On.HOME)
        tap("train_start")
        waitFor("train_go")
        rule.runOnUiThread { while (now().current!!.slot != Slot.ROW) training.next() }
        says("train_tip", "cannot move")
        tap("train_no_row")
        says("train_move", "snow angel")
        waitFor("train_use_row")
        doItAll()
        tap("train_easy")
        waitFor("train_done_today")
        assertTrue(choices().noRow)
        assertEquals(SavedPlace(0, 10), choices().places["SNOW"])
    }

    @Test fun theVoiceSaysEachPartAndItsLastWords() {
        show(On.HOME)
        tap("train_start")
        waitFor("train_go")
        val voice = ShadowTextToSpeech.getLastTextToSpeechInstance()
        ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.ENGLISH)
        rule.runOnUiThread { shadowOf(voice).onInitListener.onInit(TextToSpeech.SUCCESS) }
        fun said(text: String) = until { shadowOf(voice).spokenTextList.any { text in it } }
        repeat(4) { tap("train_go") }
        said("Squat. 8 times")
        doItAll()
        waitFor("train_finish")
        said("Workout finished")
        assertFalse(shadowOf(voice).isShutdown)
        tap("train_good")
        until { shadowOf(voice).isShutdown }
    }

    @Test fun everyPartHasWordsInBothLanguages() {
        for (lang in Lang.entries) {
            val words = RunWords(app.inLanguage(lang).resources)
            for (workout in Workout.entries) for (rung in 0..3) {
                val w = LiveWorkout.start("x", workout, 3, Slot.entries.associateWith { s -> Place(rung.coerceAtMost(s.rungs.lastIndex), 99) }, rung == 2, 0, 0)
                for (s in w.steps) {
                    val text = words.spoken(w, TrainCue.Begin(s, null))!!
                    assertTrue(text, text.isNotBlank() && '%' !in text && (lang == Lang.EN) == text.any { it in 'a'..'z' })
                }
            }
        }
    }

    @Test fun hiddenThePlanGoesBackToItsOwnLine() {
        give()
        runBlocking { FeatureSwitch(app, app.container).hide(Feature.WORKOUTS) }
        show(On.HOME)
        waitFor("run_strength")
        assertFalse(there("train_next"))
    }

    @Test fun todayTellsWhenItIsTheDay() {
        // The run of today is over, so tomorrow is free, and today has room for a workout after an easy run.
        runBlocking { repo.restore(RunRecord("r", 1, LocalDate.of(2027, 3, 20), "w1-E", RunKind.EASY, 1, 1200, 1800)) }
        show(On.ROW)
        says("run_row_text", "Workout A today")
    }

    @Test fun itIsStillThereAfterTheAppWasClosed() {
        val file = File(app.filesDir, "try.json")
        var clock = 1_000L
        val first = TrainLive(file, { clock }, { 5L })
        first.start(Workout.B, 2, emptyMap(), true)
        repeat(4) { first.next() }
        first.change(true)
        first.next()
        first.flush()
        clock = 50L
        val again = TrainLive(file, { clock }, { 6L })
        val w = again.state.value!!.workout
        assertTrue(w.paused)
        assertEquals(first.state.value!!.workout.copy(paused = true, at = 50L, stepMs = 0), w)
        clock += 60_000
        again.tick()
        assertEquals(w.step, again.state.value!!.workout.step)
        again.resume()
        again.next()
        assertEquals(Phase.REST, again.state.value!!.workout.current!!.phase)
        again.clear()
        again.flush()
        assertNull(TrainLive(file, { clock }, { 6L }).state.value)
        // Rubbish is no workout, and no crash.
        file.writeText("{\"id\":3")
        assertNull(TrainLive(file, { clock }, { 6L }).state.value)
    }

    @Test fun aSavedFileBringsThePlacesBackAndAnOldFileStillReads() = runBlocking {
        val live = TrainLive(File(app.filesDir, "try.json"), { 0L }, { 5L })
        live.start(Workout.A, 2, emptyMap(), true)
        while (!live.state.value!!.ended) live.next()
        val w = live.state.value!!.workout
        val today = LocalDate.of(2027, 3, 20)
        repo.finish(w, Felt.EASY, today, null)
        // Twice is once.
        repo.finish(w, Felt.EASY, today, null)
        assertEquals(1, runs().size)
        assertEquals(SavedPlace(0, 10), choices().places["SQUAT"])
        val text = repo.save()
        val (mine, all) = choices() to runs()
        empty()
        assertTrue(choices().places.isEmpty())
        repo.add(text)
        assertEquals(mine to all, choices() to runs())
        empty()
        assertTrue((repo.add("""{"dailyLifeRuns":1,"choices":{"starterAt":3},"runs":[]}""") as RunsAdded.Runs).matches)
        assertEquals(3, repo.state.first().choices.starterAt)
        assertTrue(choices().places.isEmpty())
    }
}
