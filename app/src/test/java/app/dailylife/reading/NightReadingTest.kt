package app.dailylife.reading

import app.dailylife.TestBase
import app.dailylife.HANG_GUARD_MS
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.stats.ReadingEntry
import app.dailylife.data.Book
import app.dailylife.lock.MutableClock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Setup is done; the clock reads 23:10 on a March night in London (UTC, as clocks have not changed yet). */
class NightApp : TestBase() {
    val clock = MutableClock(Instant.parse("2027-03-20T23:10:00Z"), ZoneId.of("Europe/London"))
    override fun createContainer() = AppContainer(this, clock).also { c ->
        runBlocking { c.settings.update { it.copy(setupDone = true) } }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp", application = NightApp::class)
class NightReadingTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<NightApp>()
    private val container get() = app.container
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun noFreeRunningTimer() {
        ReadingTicker.auto = false
    }

    @After fun cleanUp() {
        ReadingTicker.auto = true
        runCatching { scenario?.close() }
    }

    private fun launch(route: String? = null) {
        val intent = Intent(app, MainActivity::class.java).apply { if (route != null) putExtra("route", route) }
        scenario = ActivityScenario.launch(intent)
    }

    private fun seedBook() = runBlocking {
        container.library.saveBook(Book("alchemist", "The Alchemist", 208, 112))
        container.library.setCurrent("alchemist")
    }

    private fun waitFor(tag: String) = rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun readingEntries() = runBlocking {
        container.logs.logs(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 31)).first().reading
    }

    @Test
    fun showsCurrentBookAndPage() {
        seedBook()
        launch("reading")
        waitFor("reading_book")
        rule.onNodeWithText("The Alchemist").assertIsDisplayed()
        rule.onNodeWithText("112 / 208").assertIsDisplayed()
    }

    @Test
    fun saveLogsPagesAndMinutes() {
        seedBook()
        launch("reading")
        waitFor("reading_book")
        repeat(6) { rule.onNodeWithTag("reading_plus").performClick() }
        rule.onNodeWithText("118 / 208").assertIsDisplayed()
        app.clock.advance(Duration.ofMinutes(20))
        rule.onNodeWithTag("reading_save").performClick()
        rule.waitUntil(HANG_GUARD_MS) { readingEntries().isNotEmpty() }

        assertEquals(listOf(ReadingEntry(LocalDate.of(2027, 3, 20), "alchemist", 6, 20)), readingEntries())
        assertEquals(118, runBlocking { container.library.currentBook.first() }!!.currentPage)
        scenario!!.onActivity { assertTrue(it.isFinishing) }
    }

    @Test
    fun savingWithNothingReadJustFinishes() {
        seedBook()
        launch("reading")
        waitFor("reading_book")
        rule.onNodeWithTag("reading_save").performClick()
        rule.waitUntil(HANG_GUARD_MS) { scenario!!.state == androidx.lifecycle.Lifecycle.State.DESTROYED || run {
            var f = false; scenario!!.onActivity { f = it.isFinishing }; f
        } }
        assertTrue(readingEntries().isEmpty())
        assertEquals(112, runBlocking { container.library.currentBook.first() }!!.currentPage)
    }

    @Test
    fun stepperClampsAndTypedPageIsClamped() {
        seedBook()
        launch("reading")
        waitFor("reading_book")
        rule.onNodeWithTag("reading_page_input").performTextReplacement("900")
        rule.onNodeWithText("208 / 208").assertIsDisplayed()
        rule.onNodeWithTag("reading_plus").performClick()
        rule.onNodeWithText("208 / 208").assertIsDisplayed()
        rule.onNodeWithTag("reading_page_input").performTextReplacement("abc")
        rule.onNodeWithText("208 / 208").assertIsDisplayed()
        rule.onNodeWithTag("reading_page_input").performTextReplacement("0")
        rule.onNodeWithText("0 / 208").assertIsDisplayed()
        rule.onNodeWithTag("reading_minus").performClick()
        rule.onNodeWithText("0 / 208").assertIsDisplayed()
    }

    @Test
    fun noBookShowsAddBook() {
        launch("reading")
        waitFor("reading_add_book")
        rule.onNodeWithText("Add the book you're reading").assertIsDisplayed()
        rule.onNodeWithTag("reading_add_book").performClick()
        rule.onNodeWithTag("book_title").performTextInput("  Dune ")
        rule.onNodeWithTag("book_total").performTextInput("500")
        // Touch events do not reach a bottom sheet's own window under Robolectric, so the sheet is clicked semantically.
        rule.onNodeWithTag("book_save").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("reading_book")
        val book = runBlocking { container.library.currentBook.first() }
        assertNotNull(book)
        assertEquals("Dune", book!!.title)
        assertEquals(500, book.totalPages)
        assertEquals(0, book.currentPage)
        assertTrue(book.id.isNotBlank())
    }

    @Test
    fun opensByItselfOncePerNight() {
        launch()
        waitFor("reading_screen")
        assertEquals(LocalDate.of(2027, 3, 20), runBlocking { container.settings.readingShownNight.first() })
        scenario!!.close()

        launch()
        waitFor("today_no_place")
        rule.onNodeWithTag("today_no_place").assertExists()
    }

    @Test
    fun daytimeLandsOnToday() {
        app.clock.advance(Duration.ofHours(14).plusMinutes(50)) // 14:00
        launch()
        waitFor("today_no_place")
        assertTrue(rule.onAllNodes(hasTestTag("reading_screen")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun explicitRouteOpensEvenAfterItWasShownAndInDaytime() {
        runBlocking { container.settings.setReadingShownNight(LocalDate.of(2027, 3, 20)) }
        app.clock.advance(Duration.ofHours(14).plusMinutes(50))
        launch("reading")
        waitFor("reading_screen")
    }

    @Test
    fun neverOpensByItselfBeforeSetupIsDone() {
        runBlocking { container.settings.update { it.copy(setupDone = false) } }
        launch()
        waitFor("setup_root")
    }

    @Test
    fun newIntentWhileRunningOpensReadingAndRecordsTheNight() {
        app.clock.advance(Duration.ofHours(14).plusMinutes(50)) // 14:00, so it starts on Today
        launch()
        waitFor("today_no_place")
        assertEquals(null, runBlocking { container.settings.readingShownNight.first() })

        scenario!!.onActivity {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(
                it, Intent(app, MainActivity::class.java).putExtra("route", "reading"),
            )
        }
        waitFor("reading_screen")
        assertEquals(LocalDate.of(2027, 3, 21), runBlocking { container.settings.readingShownNight.first() })
    }

    @Test
    fun timerPausesWhileActivityIsStopped() {
        seedBook()
        launch("reading")
        waitFor("reading_book")
        app.clock.advance(Duration.ofMinutes(10))
        scenario!!.moveToState(androidx.lifecycle.Lifecycle.State.CREATED) // stopped
        app.clock.advance(Duration.ofMinutes(30))
        scenario!!.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        app.clock.advance(Duration.ofMinutes(5))
        rule.onNodeWithTag("reading_save").performClick()
        rule.waitUntil(HANG_GUARD_MS) { readingEntries().isNotEmpty() }
        assertEquals(15, readingEntries().single().minutes)
    }

    @Test
    fun timerIgnoresTimeWhileStopped() {
        val timer = ReadingTimer(app.clock)
        timer.resume()
        app.clock.advance(Duration.ofMinutes(10))
        timer.pause()
        app.clock.advance(Duration.ofMinutes(30))
        timer.resume()
        app.clock.advance(Duration.ofSeconds(10 * 60 + 59))
        assertEquals(20, timer.minutes())
    }

    @Test
    fun bookInputIsValidated() {
        assertEquals(NewBook("Dune", 500, 0), parseNewBook(" Dune ", "500", ""))
        assertEquals(NewBook("Dune", 500, 500), parseNewBook("Dune", "500", "500"))
        assertEquals(null, parseNewBook("  ", "500", ""))
        assertEquals(null, parseNewBook("Dune", "", ""))
        assertEquals(null, parseNewBook("Dune", "0", ""))
        assertEquals(null, parseNewBook("Dune", "abc", ""))
        assertEquals(null, parseNewBook("Dune", "500", "501"))
        assertEquals(null, parseNewBook("Dune", "500", "-1"))
    }
}
