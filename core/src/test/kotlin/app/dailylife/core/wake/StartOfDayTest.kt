package app.dailylife.core.wake

import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StartOfDayTest {
    private val london = ZoneId.of("Europe/London")

    private fun on(at: String, now: String, outcome: WakeOutcome = WakeOutcome.STOPPED, timer: Boolean = false) =
        startOfDay(listOf(WakeEntry(Instant.parse(at), "", WakeCategory.OTHER, outcome, timer = timer)), Instant.parse(now), london)

    @Test fun `from the stopped morning alarm until noon`() {
        assertEquals(true, on("2027-03-20T06:30:00Z", "2027-03-20T06:31:00Z"))
        assertEquals(true, on("2027-03-20T06:30:00Z", "2027-03-20T11:59:00Z", WakeOutcome.SOLVED))
        assertEquals(false, on("2027-03-20T06:30:00Z", "2027-03-20T12:00:00Z"))
        assertEquals(false, on("2027-03-19T06:30:00Z", "2027-03-20T06:31:00Z"), "yesterday's")
        assertEquals(false, on("2027-03-20T02:30:00Z", "2027-03-20T06:31:00Z"), "in the night")
        assertEquals(false, startOfDay(emptyList(), Instant.parse("2027-03-20T06:31:00Z"), london))
    }

    @Test fun `only an alarm that was answered`() {
        for (o in WakeOutcome.entries) assertEquals(o == WakeOutcome.STOPPED || o == WakeOutcome.SOLVED, on("2027-03-20T06:30:00Z", "2027-03-20T07:00:00Z", o), o.name)
        assertEquals(false, on("2027-03-20T06:30:00Z", "2027-03-20T07:00:00Z", timer = true))
    }

    @Test fun `noon is noon where the user is`() {
        // Summer time: 11:30 UTC is 12:30.
        assertEquals(false, on("2027-06-20T06:30:00Z", "2027-06-20T11:30:00Z"))
    }
}
