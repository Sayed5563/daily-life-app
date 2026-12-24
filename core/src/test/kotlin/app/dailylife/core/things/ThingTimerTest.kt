package app.dailylife.core.things

import app.dailylife.core.limit.TimeLimitRecord
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ThingTimerTest {
    private val read = Thing("a", "Read", minutes = 20)
    private fun ran(id: String, minutes: Int) = TimeLimitRecord(id, Instant.EPOCH, 20, minutes, 0)

    @Test
    fun whatWasDoneTodayComesOffAndAFullRunStartsAgain() {
        assertEquals(20, ThingTimer.left(read, emptyList()))
        assertEquals(12, ThingTimer.left(read, listOf(ran("thing:a", 5), ran("thing:a", 3), ran("thing:b", 9), ran("gaming", 7))))
        assertEquals(20, ThingTimer.left(read, listOf(ran("thing:a", 8), ran("thing:a", 12))))
        assertEquals(0, ThingTimer.left(read.copy(minutes = null), emptyList()))
    }

    @Test
    fun aThingsTimerIsNotGaming() {
        assertEquals(37, GamingBudget.used(listOf(ran("gaming", 30), ran("thing:a", 20), ran("old-block", 7))))
        assertEquals("a", ThingTimer.thingId(ThingTimer.id("a")))
        assertNull(ThingTimer.thingId("gaming"))
    }
}
