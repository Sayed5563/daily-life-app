package app.dailylife.core.limit

import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TimeLimitTest {
    private val start = Instant.parse("2027-03-20T15:00:00Z")
    private val session = TimeLimitSession("gaming", start, 120)
    private fun at(minutes: Long) = start.plus(Duration.ofMinutes(minutes))

    @Test
    fun endsAtIsStartPlusLimit() {
        assertEquals(at(120), session.endsAt)
    }

    @Test
    fun extendOnceAddsFifteen() {
        val extended = session.extend()!!
        assertEquals(at(135), extended.endsAt)
        assertTrue(extended.extended)
    }

    @Test
    fun secondExtendIsRefused() {
        assertNull(session.extend()?.extend())
    }

    @Test
    fun finishAfterExtensionLogsOvertime() {
        val record = session.extend()!!.finish(at(130))
        assertEquals(TimeLimitRecord("gaming", start, 120, 130, 10), record)
    }

    @Test
    fun finishEarlyNoOvertime() {
        val record = session.finish(at(60))
        assertEquals(60, record.usedMinutes)
        assertEquals(0, record.overtimeMinutes)
    }

    @Test
    fun partialMinutesRoundDownAndNeverNegative() {
        assertEquals(1, session.finish(at(1).plusSeconds(59)).usedMinutes)
        assertEquals(0, session.finish(at(-5)).usedMinutes)
    }
}
