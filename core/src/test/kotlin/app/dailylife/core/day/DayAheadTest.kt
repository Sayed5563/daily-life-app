package app.dailylife.core.day

import app.dailylife.core.meals.Meal
import app.dailylife.core.meals.MealBook
import app.dailylife.core.meals.Words
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.prayer.SlotTime
import app.dailylife.core.run.RunKind
import app.dailylife.core.run.RunRecord
import app.dailylife.core.run.StarterPlan
import app.dailylife.core.stats.PrayerMark
import app.dailylife.core.stats.WeekReview
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeEntry
import app.dailylife.core.wake.WakeOutcome
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DayAheadTest {
    private val zone = ZoneId.of("Europe/London")
    private val date = LocalDate.of(2027, 3, 20)
    private fun at(h: Int, m: Int = 0, d: LocalDate = date) = d.atTime(h, m).atZone(zone)
    private fun day(d: LocalDate = date) = PrayerDay(
        d, listOf(
            SlotTime(PrayerSlot.FAJR, at(4, 22, d), at(6, 10, d)), SlotTime(PrayerSlot.DHUHR_ASR, at(12, 14, d), at(18, 18, d)),
            SlotTime(PrayerSlot.MAGHRIB_ISHA, at(18, 35, d), at(23, 20, d)),
        ),
    )
    private fun meal(id: String, h: Int) = Meal(id, Words(id, id), LocalTime.of(h, 0), listOf("x"))

    @Test fun theLightFollowsTheRealDay() {
        assertEquals(Sky(Light.NIGHT, Light.NIGHT, 0f), skyAt(at(2), day()))
        assertEquals(Sky(Light.NIGHT, Light.DAWN, 0.5f), skyAt(at(4, 37), day()))
        assertEquals(Light.DAWN, skyAt(at(5, 30), day()).from)
        assertEquals(Sky(Light.DAY, Light.DAY, 0f), skyAt(at(12), day()))
        assertEquals(Sky(Light.DUSK, Light.DUSK, 0f), skyAt(at(18, 20), day()))
        assertEquals(Sky(Light.NIGHT, Light.NIGHT, 0f), skyAt(at(22), day()))
        assertEquals(Light.DAY, skyAt(at(13), null).from)
        // Every minute has a light, and it never jumps by itself.
        (0 until 24 * 60).forEach { m -> assertTrue(skyAt(at(0).plusMinutes(m.toLong()), day()).at in 0f..1f) }
    }

    @Test fun theLightKeepsItsOrderWhereNightsAreShort() {
        val short = PrayerDay(date, listOf(SlotTime(PrayerSlot.FAJR, at(2, 30), at(2, 40)), SlotTime(PrayerSlot.DHUHR_ASR, at(13), at(23, 30)), SlotTime(PrayerSlot.MAGHRIB_ISHA, at(23, 50), at(23, 59))))
        assertEquals(Light.DAWN, skyAt(at(3), short).from)
        assertEquals(Light.DAY, skyAt(at(5), short).from)
        assertEquals(Light.DUSK, skyAt(at(23, 45), short).from)
    }

    @Test fun aRunClashesWithPrayersAndMeals() {
        val free = RunDay(day(), emptySet(), listOf(meal("lunch", 13)))
        assertEquals(emptyList<Clash>(), free.clashes(at(15), 60))
        assertEquals(listOf(Clash.PrayerStarts(PrayerSlot.DHUHR_ASR, at(12, 14))), free.clashes(at(12), 40))
        assertEquals(listOf<Clash>(Clash.MealDuring(meal("lunch", 13), at(13))), free.clashes(at(12, 30), 40))
        assertEquals(listOf<Clash>(Clash.MealBefore(meal("lunch", 13), at(13))), free.clashes(at(13, 30), 40))
        assertEquals(emptyList<Clash>(), free.clashes(at(13, 45), 40))
        // Its time runs out: first, and only while it is not ticked.
        assertEquals(listOf(Clash.PrayerEnds(PrayerSlot.DHUHR_ASR, at(18, 18)), Clash.PrayerStarts(PrayerSlot.MAGHRIB_ISHA, at(18, 35))), free.clashes(at(18), 40))
        assertEquals(1, RunDay(day(), setOf(PrayerSlot.DHUHR_ASR), emptyList()).clashes(at(18), 40).size)
    }

    @Test fun aFreeTimeIsOneThatReallyIsFree() {
        val d = RunDay(day(), emptySet(), listOf(meal("lunch", 13)))
        assertEquals(LocalTime.of(13, 45), d.freeStart(at(12, 5), 50))
        assertEquals(LocalTime.of(18, 45), d.freeStart(at(18), 40))
        assertNull(d.freeStart(at(21, 5), 40))
        assertEquals(30, StarterPlan.free(20).aboutMinutes)
    }

    @Test fun wakingIsOfferedOnlyWhenNothingRings() {
        val next = day(date.plusDays(1))
        assertEquals(next, morningAhead(at(20), day(), next))
        assertNull(morningAhead(at(12), day(), next))
        assertEquals(day(), morningAhead(at(1), day(), next))
        fun t(h: Int, m: Int) = at(h, m, date.plusDays(1))
        assertEquals(listOf(WakeIdea(WakeReason.FAJR, t(4, 25)), WakeIdea(WakeReason.SUNRISE, t(5, 25))), wakeIdeas(at(20), next, null, emptyList()))
        assertEquals(emptyList<WakeIdea>(), wakeIdeas(at(20), next, null, listOf(t(5, 0).toInstant())))
        // An alarm at nine does not wake anyone for Fajr, nor for a run at eight.
        assertEquals(3, wakeIdeas(at(20), next, LocalTime.of(8, 0), listOf(t(9, 0).toInstant())).size)
        assertEquals(emptyList<WakeIdea>(), wakeIdeas(at(20), next, LocalTime.of(8, 0), listOf(t(5, 0).toInstant())))
        // An evening run wakes nobody.
        assertEquals(2, wakeIdeas(at(20), next, LocalTime.of(18, 0), emptyList()).size)
    }

    @Test fun aWeekStandsBesideTheSameDaysOfTheOneBefore() {
        val monday = LocalDate.of(2027, 3, 15)
        val wed = monday.plusDays(2)
        fun mark(d: LocalDate) = PrayerMark(d, PrayerSlot.FAJR, true)
        fun run(id: String, d: LocalDate) = RunRecord(id, 0, d, "x", RunKind.EASY, 1, 1800, 2400, 5.0)
        fun up(d: LocalDate, h: Int, m: Int, o: WakeOutcome = WakeOutcome.STOPPED) = WakeEntry(at(h, m, d).toInstant(), "", WakeCategory.OTHER, o, snoozes = 1, end = at(h, m, d).toInstant())
        val r = WeekReview.of(
            monday, wed, listOf(mark(monday), mark(wed), mark(monday.minusDays(7)), mark(monday.minusDays(2)), PrayerMark(wed, PrayerSlot.DHUHR_ASR, false)),
            listOf(run("a", monday), run("b", monday.minusDays(6)), run("c", monday.minusDays(1))), MealBook(emptyList(), emptyList()),
            listOf(up(monday, 6, 0), up(monday, 8, 0), up(wed, 7, 0), up(wed, 15, 0), up(monday.minusDays(7), 7, 30), up(wed, 6, 0, WakeOutcome.SKIPPED_QUIET)), zone,
        )
        assertEquals(2, r.now.prayers)
        assertEquals(9, r.now.prayersOf)
        assertEquals(5.0, r.now.km)
        assertEquals(LocalTime.of(6, 30), r.now.upAt)
        assertEquals(2, r.now.mornings)
        assertEquals(4, r.now.snoozes)
        // Friday to Sunday of the week before are left out: this week has not had them yet.
        assertEquals(1, r.before!!.prayers)
        assertEquals(1, r.before!!.runs)
        assertEquals(LocalTime.of(7, 30), r.before!!.upAt)
        assertNull(WeekReview.of(monday, wed, listOf(mark(monday)), emptyList(), MealBook(emptyList(), emptyList()), emptyList(), zone).before)
    }
}
