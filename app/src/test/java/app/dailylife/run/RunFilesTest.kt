package app.dailylife.run

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.dailylife.core.run.LiveRun
import app.dailylife.core.run.PaceRange
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunLoad
import app.dailylife.core.run.RunStep
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.run.StepKind
import app.dailylife.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The plan here is made up and is no training advice. The user's own plan is never in the code. */
internal object MadeUpRuns {
    val today: LocalDate = LocalDate.of(2027, 3, 20)
    private const val REST = """{"d":"x","load":"rest","items":[]}"""
    private fun day(load: String, items: String) = """{"d":"x","load":"$load","items":[$items]}"""
    private fun week(n: Int, phase: String, vararg days: String) = """{"n":$n,"phase":"$phase","total":${n * 7},"days":[${(days.toList() + List(7) { REST }).take(7).joinToString()}]}"""

    val plan = """{"format":"sayedhelth-plan-1","title":"Made up","paces":{
        "9h00":{"easy":["11:11","12:22"],"mp":["10:01","10:09"],"interval":["9:01","9:09"]},
        "8h00":{"easy":["10:11","11:22"],"mp":["9:31","9:39"],"interval":["8:01","8:09"]}},"weeks":[
        ${week(1, "prep", day("low", """{"t":"easy","km":1.1,"strides":2},{"t":"strength","min":11}"""), day("low", """{"t":"strength","min":12}"""),
        day("high", """{"t":"speed","warm":3,"reps":2,"work":{"m":111},"wp":"interval","rec":1.5,"cool":4,"estKm":2.2}"""))},
        ${week(2, "race", day("medium", """{"t":"long","km":3.3,"parts":[{"km":1.3,"p":"easy"},{"km":2,"p":"mp"}]}"""),
        day("high", """{"t":"speed","warm":3,"reps":3,"work":{"min":2},"wp":"mp","rec":0,"cool":4}"""), day("high", """{"t":"race","km":4.4}"""))}]}"""

    /** The same with a day that cannot be read. */
    val damaged = plan.replace(""""km":4.4""", """"km":"far"""")

    fun oldCopy(log: String, plan: String? = null, place: Int = 0, runPlace: Int = 0): String = buildJsonObject {
        put("oldAppCopy", 1)
        putJsonObject("data") {
            put("hooreya-plan-v1", """{"days":{}}""")
            put("sayedhelth-run-v1", """{"pos":$runPlace,"log":$log,"deleted":[]}""")
            if (plan != null) put("sayedhelth-kmplan-v1", """{"plan":$plan,"pos":$place,"goal":"8h00"}""")
        }
    }.toString()

    const val LOG = """[
        {"id":"c","at":"2027-03-10T18:00:00.000Z","day":"2027-03-10","session":"m1a","runSec":700.0,"totalSec":701,"km":1.15,"effort":2,"note":"","complete":true,"t":3},
        {"id":"b","at":"2027-03-05T18:00:00.000Z","day":"2027-03-05","session":"m1b","runSec":0,"totalSec":720,"km":null,"effort":null,"note":"","complete":true,"t":2},
        {"id":"a","at":"2027-03-01T18:00:00.000Z","day":"2027-03-01","session":"w1-E","runSec":600,"totalSec":1200,"km":null,"effort":5,"note":"warm","complete":false,"t":1}]"""
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RunFilesTest {
    private val clock = Clock.fixed(Instant.parse("2027-03-20T12:00:00Z"), ZoneOffset.UTC)
    private val dbs = mutableListOf<AppDatabase>()
    private lateinit var repo: RunRepository
    private val today = MadeUpRuns.today

    private fun fresh() = RunRepository(
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build().also { dbs += it }, clock,
    )

    @Before fun setUp() { repo = fresh() }

    @After fun tearDown() = dbs.forEach { it.close() }

    private fun add(text: String, to: RunRepository = repo) = runBlocking { to.add(text) }
    private fun state(of: RunRepository = repo) = runBlocking { of.state.first() }
    private fun runs(of: RunRepository = repo) = runBlocking { of.runs.first() }

    @Test fun thePlanIsReadAsItIs() {
        val read = readPlan(RunJson.parseToJsonElement(MadeUpRuns.plan).jsonObject)!!
        assertEquals(emptyList<String>(), read.unread)
        val s = read.plan.sessions
        assertEquals(listOf("m1a", "m1b", "m1c", "m2a", "m2b", "m2c"), s.map { it.key })
        assertEquals(listOf(RunKind.EASY, RunKind.STRENGTH, RunKind.SPEED, RunKind.LONG, RunKind.SPEED, RunKind.RACE), s.map { it.kind })
        assertEquals(listOf(RunStep(StepKind.EASY, metres = 1100)), s[0].steps)
        assertEquals(2 to 11, s[0].strides to s[0].strength)
        assertEquals(
            listOf(
                RunStep(StepKind.WARM_EASY, 180), RunStep(StepKind.FAST, metres = 111, rep = 1, reps = 2), RunStep(StepKind.REST, 90, rep = 1, reps = 2),
                RunStep(StepKind.FAST, metres = 111, rep = 2, reps = 2), RunStep(StepKind.REST, 90, rep = 2, reps = 2), RunStep(StepKind.COOL_EASY, 240),
            ),
            s[2].steps,
        )
        assertEquals(listOf(RunStep(StepKind.EASY, metres = 1300), RunStep(StepKind.MARATHON, metres = 2000)), s[3].steps)
        assertEquals(5, s[4].steps.size)
        assertEquals(RunLoad.HIGH, s[5].load)
        assertEquals(PaceRange(671, 742), read.plan.pace("9h00", StepKind.WARM_EASY))
        assertEquals(PaceRange(481, 489), read.plan.pace("8h00", StepKind.FAST))
        assertNull(read.plan.pace("8h00", StepKind.REST))
    }

    @Test fun aDayThatCannotBeReadIsTold() {
        assertEquals(RunsAdded.Plan(PlanNews.ADDED, listOf("2 wed")), add(MadeUpRuns.damaged))
        assertEquals(5, state().plan.sessions.size)
    }

    @Test fun addingThePlan() {
        assertFalse(state().usesMarathon)
        assertEquals(RunsAdded.Plan(PlanNews.ADDED, emptyList()), add("\uFEFF" + MadeUpRuns.plan))
        assertTrue(state().usesMarathon)
        assertEquals("m1a", state().progress.next!!.key)
        runBlocking { repo.move { it.pick("m2a") } }
        assertEquals(RunsAdded.Plan(PlanNews.ALREADY, emptyList()), add(MadeUpRuns.plan))
        assertEquals("m2a", state().progress.next!!.key)
        assertEquals(RunsAdded.Plan(PlanNews.REPLACED, emptyList()), add(MadeUpRuns.plan.replace("1.1", "1.2")))
        assertEquals("m1a", state().progress.next!!.key)
    }

    @Test fun otherFilesChangeNothing() {
        listOf("", "x", "[]", "{}", """{"dailyLifeMeals":1}""", """{"oldAppCopy":1,"data":{"smart-alarm:v1":"{}"}}""", """{"format":"sayedhelth-plan-1","weeks":[]}""",
            """{"dailyLifeRuns":2,"choices":{}}""").forEach { assertEquals(it, RunsAdded.Wrong, add(it)) }
        assertEquals(RunChoices(), state().choices)
    }

    @Test fun theOldAppsCopy() {
        val r = add(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, place = 3, runPlace = 1)) as RunsAdded.Runs
        assertTrue(r.toString(), r.matches)
        assertEquals(RunTotals(3, 1, 1.2, 21, 2, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10)), r.file)
        assertEquals(3, r.added)
        assertEquals(PlanNews.ADDED, r.plan!!.news)
        assertTrue(r.place)
        val s = state()
        assertEquals("m2a", s.progress.next!!.key)
        assertEquals("8h00", s.goal)
        assertEquals(1, s.choices.starterAt)
        assertEquals(listOf(RunKind.EASY, RunKind.STRENGTH, RunKind.EASY), runs().map { it.kind })
        assertEquals("warm", runs().last().note)

        val again = add(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, place = 5)) as RunsAdded.Runs
        assertEquals(0, again.added)
        assertTrue(again.matches)
        assertEquals("m2a", state().progress.next!!.key)
        assertEquals(3, runs().size)
    }

    @Test fun whatCannotBeReadIsCounted() {
        val r = add(MadeUpRuns.oldCopy("""[{"id":"x","session":"free","runSec":60,"km":2,"complete":true},{"id":"y","at":"2027-03-10T18:00:00Z","day":"2027-03-10","session":"free","runSec":60,"totalSec":60,"km":1,"complete":true},7]""")) as RunsAdded.Runs
        assertFalse(r.matches)
        assertEquals(2, r.unread)
        assertEquals(3 to 1, r.file.count to r.app.count)
    }

    @Test fun runsWithoutThePlanThenThePlan() {
        add(MadeUpRuns.oldCopy(MadeUpRuns.LOG))
        assertEquals(RunKind.OTHER, runs().first().kind)
        add(MadeUpRuns.plan)
        // The furthest finished run is known, so the plan goes on after it.
        assertEquals("m1c", state().progress.next!!.key)
    }

    @Test fun savingAndAddingItBack() = filesGoRound()

    @Test fun savingAndAddingItBackInArabic() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            filesGoRound()
            assertEquals("7:05", paceText(425))
            assertEquals("12.3", kmText(12.34))
        } finally {
            Locale.setDefault(before)
        }
    }

    private fun filesGoRound() {
        add(MadeUpRuns.oldCopy(MadeUpRuns.LOG, MadeUpRuns.plan, place = 3))
        runBlocking { repo.change { it.choices.copy(days = listOf(2, 4, 7), voice = false) } }
        val text = runBlocking { repo.save() }
        val other = fresh()
        val r = add(text, other) as RunsAdded.Runs
        assertTrue(r.toString(), r.matches)
        assertEquals(runs(), runs(other))
        assertEquals(state(), state(other))
        assertEquals(text, runBlocking { other.save() })
        // A run that is different here stays as it is.
        val changed = add(text.replace("\"warm\"", "\"cold\"")) as RunsAdded.Runs
        assertEquals(1, changed.kept)
        assertEquals("warm", runs().last().note)
    }

    @Test fun aFinishedRunMovesThePlanOnOnlyOnce() {
        add(MadeUpRuns.plan)
        val s = state().progress.next!!
        val run = LiveRun("live", s, listOf(null), 0, 0, elapsed = 700_000, running = 700_000, metres = 1100.0)
        runBlocking { repo.finish(run, 1.1, 3, today); repo.finish(run, 9.9, 3, today) }
        assertEquals(listOf(1.1), runs().map { it.km })
        assertEquals("m1c", state().progress.next!!.key)
        assertEquals("m1b", state().progress.strength(runs(), today)!!.key)
        runBlocking { repo.strengthDone(state().progress.strength(runs(), today)!!, today) }
        assertNull(state().progress.strength(runs(), today))
        assertEquals("m1c", state().progress.next!!.key)
        // Too short: kept, but the same run comes again.
        val short = LiveRun("short", state().progress.next!!, listOf(null), 0, 0, elapsed = 60_000)
        runBlocking { repo.finish(short, null, null, today) }
        assertEquals("m1c", state().progress.next!!.key)
        assertFalse(runs().first { it.id == "short" }.complete)
        // A free run leaves the plan alone.
        runBlocking { repo.finish(LiveRun("free", StarterPlan.free(15), listOf(null), 0, 0), null, null, today) }
        assertEquals("m1c", state().progress.next!!.key)
    }
}
