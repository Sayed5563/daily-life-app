package app.dailylife.core.focus

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FocusTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(day: Int, h: Int, m: Int = 0): Instant = ZonedDateTime.of(2027, 3, day, h, m, 0, 0, zone).toInstant()
    private fun day(d: Int) = LocalDate.of(2027, 3, d)
    private val study = FocusPlan(false, 60, FocusBlocks(25, 5, 15, 2))
    private val read = FocusPlan(false, 30)
    private val plans = mapOf("s" to study, "r" to read)
    private fun FocusState.minutes(id: String, d: Int, now: Instant) = spent(id, day(d), now, zone).toMinutes()

    @Test fun aBlockTurnsIntoABreakAndTheSecondOneIntoALongBreak() {
        var s = FocusState().start("s", study, at(5, 10), zone)
        assertEquals(at(5, 10, 25), s.run!!.ends)
        s = s.advance(at(5, 11), zone, plans).first
        assertEquals(FocusPhase.BREAK, s.run!!.phase)
        assertEquals(at(5, 10, 30), s.run!!.ends)
        assertEquals(25, s.minutes("s", 5, at(5, 11)))
        s = s.start("s", study, at(5, 11), zone)
        assertEquals(2, s.run!!.block)
        s = s.endBlock(at(5, 11, 10), zone, study)
        assertEquals(at(5, 11, 25), s.run!!.ends)
        assertEquals(2, s.blocks(day(5), "s"))
        assertEquals(35, s.minutes("s", 5, at(5, 12)))
        assertEquals(at(5, 11, 30), s.longerBreak(5, at(5, 11, 20)).run!!.ends)
    }

    @Test fun pausedTimeDoesNotCount() {
        val s = FocusState().start("s", study, at(5, 10), zone).pause(at(5, 10, 10), zone)
        assertEquals(10, s.minutes("s", 5, at(5, 12)))
        val on = s.resume(at(5, 12))
        assertEquals(at(5, 12, 15), on.run!!.ends)
        assertEquals(20, on.minutes("s", 5, at(5, 12, 10)))
        assertEquals(on, s.start("s", study, at(5, 12), zone))
    }

    @Test fun startingAnotherThingClosesTheFirst() {
        val s = FocusState().start("s", study, at(5, 10), zone).start("r", read, at(5, 10, 12), zone)
        assertEquals("r", s.run!!.thing)
        assertEquals(12, s.minutes("s", 5, at(5, 11)))
        assertEquals(1, s.blocks(day(5), "s"))
        assertNull(s.done(at(5, 10, 30), zone).run)
        assertEquals(18, s.done(at(5, 10, 30), zone).minutes("r", 5, at(5, 11)))
    }

    @Test fun aForgottenClockStopsWhereItAsked() {
        val s = FocusState().start("r", read, at(5, 10), zone)
        assertNull(s.advance(at(5, 12, 10), zone, plans).second)
        val (stopped, when_) = s.advance(at(6, 9), zone, plans)
        assertEquals(at(5, 12), when_)
        assertEquals(120, stopped.minutes("r", 5, at(6, 9)))
        assertNull(s.seen(at(5, 11, 50)).advance(at(5, 13), zone, plans).second)
    }

    @Test fun nightWorkCountsForTheEveningBefore() {
        val s = FocusState().start("r", read, at(5, 23, 30), zone).done(at(6, 0, 30), zone)
        assertEquals(60, s.minutes("r", 5, at(6, 9)))
        val over = FocusState().start("r", read, at(6, 3, 30), zone).done(at(6, 4, 30), zone)
        assertEquals(30, over.minutes("r", 5, at(6, 9)))
        assertEquals(30, over.minutes("r", 6, at(6, 9)))
    }

    @Test fun streakAndLimits() {
        var s = FocusState()
        for (d in 3..5) s = s.tidy(at(d, 9), zone, plans + ("g" to FocusPlan(true, 60))).start("r", read, at(d, 10), zone).done(at(d, 10, 40), zone)
        assertEquals(3, s.streak("r", at(5, 12), zone))
        assertEquals(0, s.streak("s", at(5, 12), zone))
        assertEquals(3, s.streak("g", at(5, 12), zone))
        // A higher goal today leaves the days before as they were.
        val more = s.tidy(at(5, 12), zone, mapOf("r" to read.copy(minutes = 90)))
        assertEquals(2, more.streak("r", at(5, 12), zone))
        assertNull(s.met("new", day(5), at(5, 12), zone))
    }

    @Test fun oldDaysAreForgotten() {
        val s = FocusState().start("r", read, at(5, 10), zone).done(at(5, 11), zone)
        assertEquals(0, s.tidy(at(5, 10) + Duration.ofDays(100), zone, plans).spans.size)
    }
}
