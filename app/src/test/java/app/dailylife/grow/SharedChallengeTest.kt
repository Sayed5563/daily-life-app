package app.dailylife.grow

import app.dailylife.TestBase
import app.dailylife.HANG_GUARD_MS
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.grow.Skill
import app.dailylife.core.grow.SkillStep
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.lock.MutableClock
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.robolectric.Shadows.shadowOf
import app.dailylife.today.SystemChecks
import app.dailylife.today.TodayState
import app.dailylife.today.TodayUi
import app.dailylife.today.TodayViewModel
import androidx.test.core.app.ApplicationProvider
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val London = ZoneId.of("Europe/London")
private val Day = LocalDate.of(2027, 3, 20)

class SharedChallengeApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T13:00:00Z"), London)
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking {
            c.settings.update { it.copy(setupDone = true, place = Place("Leeds", Coordinates(53.8008, -1.5491), London)) }
            c.plan.seedIfEmpty()
        }
    }
    override val rescheduleOnStart = false
}

/** The Today and Grow tabs share one challenge, one skip count and one countdown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SharedChallengeApp::class)
class SharedChallengeTest {
    private val app = ApplicationProvider.getApplicationContext<SharedChallengeApp>()
    private val c get() = app.container

    private val grow = GrowViewModel(c.library, c.logs, c.settings, app.clock, c.challengeSession, newId = { "id" })
    private val today = TodayViewModel(
        c.settings, c.plan, c.logs, app.clock, c.challengeSession, SystemChecks({ true }, { true }, { true }),
    )

    // Under Robolectric the test thread is the main thread, so view-model work (which runs on main) only
    // makes progress while the looper is idled; flows are kept collected in the background and polled.
    private val background = CoroutineScope(Dispatchers.Default)

    init {
        background.launch { grow.state.collect {} }
        background.launch { today.state.collect {} }
    }

    @After fun stop() { background.cancel() }

    private fun <T : Any> poll(read: () -> T?): T {
        val deadline = System.currentTimeMillis() + HANG_GUARD_MS
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            read()?.let { return it }
            check(System.currentTimeMillis() < deadline) { "Condition still not satisfied after $HANG_GUARD_MS ms" }
            Thread.sleep(25)
        }
    }

    private fun todayUi(ok: (TodayUi) -> Boolean = { true }): TodayUi = poll {
        (today.state.value as? TodayState.Ready)?.ui?.takeIf(ok)
    }

    private fun growUi(ok: (GrowUi) -> Boolean = { true }): GrowUi = poll { grow.state.value?.takeIf(ok) }

    private fun doneEntry(): ChallengeEntry = poll {
        runBlocking { c.logs.logs(Day, Day).first().challenges }.singleOrNull()?.takeIf { it.done }
    }

    private fun saved() = runBlocking { c.logs.logs(Day, Day).first().challenges }

    @Test
    fun skipInGrowShowsTheSameIdeaOnToday() {
        growUi()
        grow.anotherIdea()
        val second = ChallengePicker.forDate(Day, emptySet(), 1)
        assertEquals(second, todayUi { it.challenge.idea == second }.challenge.idea)
        // And the other way round.
        todayUi()
        today.anotherIdea()
        assertEquals(ChallengePicker.forDate(Day, emptySet(), 2), growUi { it.challenge.idea?.id != second.id }.challenge.idea)
    }

    @Test
    fun ownChallengeFromGrowIsKeptWhenFinishedOnToday() {
        runBlocking { c.logs.saveChallenge(ChallengeEntry(Day, null, null, "Call my uncle", false, "first note")) }
        assertEquals("Call my uncle", todayUi { it.challenge.entry != null }.let { it.challenge.text(it.lang) })
        today.finishChallenge()
        val entry = doneEntry()
        assertEquals(ChallengeEntry(Day, null, null, "Call my uncle", true, "first note"), entry)
    }

    @Test
    fun ownChallengeSavedInGrowShowsOnToday() {
        growUi()
        grow.saveOwnChallenge("Call my uncle")
        todayUi { it.challenge.entry?.text == "Call my uncle" }
        today.finishChallenge()
        val entry = doneEntry()
        assertEquals(ChallengeEntry(Day, null, null, "Call my uncle", true, ""), entry)
    }

    @Test
    fun skillStepChallengeKeepsItsStepWhenFinishedOnToday() {
        val step = SkillStep("s1", "Omelette")
        runBlocking { c.library.saveSkill(Skill("cooking", "Cooking", listOf(step))) }
        growUi()
        grow.useStepAsChallenge(step)
        todayUi { it.challenge.entry?.skillStepId == "s1" }
        today.finishChallenge()
        val entry = doneEntry()
        assertEquals(ChallengeEntry(Day, null, "s1", "Omelette", true, ""), entry)
    }

    @Test
    fun countdownStartedInGrowShowsTheSameTimeOnToday() {
        growUi()
        grow.startChallenge()
        app.clock.advance(Duration.ofMinutes(2))
        today.tick()
        assertEquals(Duration.ofMinutes(13), todayUi { it.challengeRemaining == Duration.ofMinutes(13) }.challengeRemaining)
        grow.tick()
        assertEquals(Duration.ofMinutes(13), growUi { it.remaining == Duration.ofMinutes(13) }.remaining)
    }

    @Test
    fun swappingTheEntryStopsTheCountdown() {
        growUi()
        grow.startChallenge()
        grow.saveOwnChallenge("Call my uncle")
        todayUi { it.challenge.entry != null && it.challengeRemaining == null }
        assertNull(c.challengeSession.startedAt(Day))
    }

    @Test
    fun sessionResetsOnADateChange() {
        val clock = Clock.fixed(Instant.parse("2027-03-20T13:00:00Z"), London)
        val s = ChallengeSession(clock)
        val next = Day.plusDays(1)
        s.another(Day); s.another(Day); s.start(Day)
        assertEquals(2, s.skip(Day))
        assertEquals(clock.instant(), s.startedAt(Day))
        // Another date sees nothing, and its first change starts clean.
        assertEquals(0, s.skip(next))
        assertNull(s.startedAt(next))
        s.another(next)
        assertEquals(1, s.skip(next))
        assertNull(s.startedAt(next))
        assertEquals(0, s.skip(Day))
    }
}
