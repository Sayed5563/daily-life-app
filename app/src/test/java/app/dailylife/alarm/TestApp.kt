package app.dailylife.alarm

import app.dailylife.TestBase
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** Application used by Robolectric tests: fixed clock, no start-up scheduling. */
class TestApp : TestBase() {
    override fun createContainer() =
        AppContainer(this, Clock.fixed(Instant.parse("2027-03-20T13:00:00Z"), ZoneId.of("Europe/London")))

    override val rescheduleOnStart = false
}
