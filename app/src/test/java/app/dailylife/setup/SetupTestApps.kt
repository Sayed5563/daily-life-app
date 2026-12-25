package app.dailylife.setup

import app.dailylife.TestBase
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Place
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking

val Leeds = Place("Leeds", Coordinates(53.8008, -1.5491), ZoneId.systemDefault())

/** Knows Leeds by GPS and by typing; every other typed city is unknown. */
class FakeLocationFinder(private val gps: Place? = Leeds) : LocationFinder {
    override suspend fun current(): Place? = gps
    override suspend fun search(text: String): Place? = if (text.trim().equals("Leeds", ignoreCase = true)) Leeds else null
}

val FakeApps = listOf(AppEntry("com.instagram.android", "Instagram"), AppEntry("com.google.android.youtube", "YouTube"))

val TestClock: Clock = Clock.fixed(Instant.parse("2027-03-20T13:00:00Z"), ZoneId.of("Europe/London"))

/** A fresh install: setup has not been done. */
open class SetupTestApp : TestBase() {
    protected open val finder: LocationFinder = FakeLocationFinder()
    override fun createContainer() = AppContainer(this, TestClock, finder) { FakeApps }
    override val rescheduleOnStart = false
}

/** A phone that cannot work out where it is. */
class NoLocationTestApp : SetupTestApp() {
    override val finder: LocationFinder = FakeLocationFinder(gps = null)
}

/** Setup already finished. */
class SetupDoneTestApp : SetupTestApp() {
    override fun createContainer(): AppContainer = super.createContainer().also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true) } }
    }
}
