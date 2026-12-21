package app.dailylife.reading

import app.dailylife.HANG_GUARD_MS
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.dailylife.data.Book
import app.dailylife.core.settings.Lang
import app.dailylife.ui.motion.FakeHaptic
import app.dailylife.ui.motion.LocalHaptic
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp", application = NightApp::class)
class NightReadingHapticTest {
    @get:Rule
    val rule = createComposeRule()

    private val app = ApplicationProvider.getApplicationContext<NightApp>()
    private val container get() = app.container

    @Before fun noFreeRunningTimer() { ReadingTicker.auto = false }
    @After fun restore() { ReadingTicker.auto = true }

    @Test
    fun saveAndSleepWellTicksButOpeningTheScreenDoesNot() {
        runBlocking {
            container.library.saveBook(Book("alchemist", "The Alchemist", 208, 112))
            container.library.setCurrent("alchemist")
        }
        val haptic = FakeHaptic()
        var done = 0
        val vm = ReadingViewModel(container.library, container.logs, container.settings, container.clock)
        rule.setContent {
            DailyLifeTheme(Lang.EN) {
                CompositionLocalProvider(LocalHaptic provides haptic) { NightReadingScreen(vm, container.clock) { done++ } }
            }
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("reading_book")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
        assertEquals(0, haptic.ticks)
        rule.onNodeWithTag("reading_plus").performClick()
        assertEquals("stepping the page is not an important tap", 0, haptic.ticks)
        rule.onNodeWithTag("reading_save").performClick()
        assertEquals(1, haptic.ticks)
    }
}
