package app.dailylife.ui

import app.dailylife.TestBase
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.HANG_GUARD_MS
import app.dailylife.MainActivity
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.setup.FakeApps
import app.dailylife.setup.FakeLocationFinder
import app.dailylife.setup.TestClock
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Set up, with a city found in Arabic. */
class ArabicCityTestApp : TestBase() {
    private val london = ZoneId.of("Europe/London")
    override fun createContainer() = AppContainer(this, TestClock, FakeLocationFinder()) { FakeApps }.also { c ->
        runBlocking {
            c.settings.update {
                it.copy(setupDone = true, place = Place("ليدز", Coordinates(53.8008, -1.5491), london, mapOf(Lang.EN to "Leeds", Lang.AR to "ليدز")))
            }
        }
    }
    override val rescheduleOnStart = false
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h500dp", application = ArabicCityTestApp::class)
class LanguageSwitchTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun has(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun shows(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun until(what: () -> Boolean) = rule.waitUntil(HANG_GUARD_MS, what)
    private fun choose(lang: Lang) {
        val language = requireNotNull(rule.activity.languageForTest)
        rule.runOnIdle { language.choose(lang) }
        runBlocking { (rule.activity.application as DailyLifeApp).container.settings.update { it.copy(lang = lang) } }
    }
    private fun heroHeight() = rule.onNodeWithTag("today_hero").fetchSemanticsNode().size.height

    @Test
    fun switchesInPlaceWithoutARestart() {
        until { has("countdown") }
        val activity = rule.activity
        assertTrue("the English screen has the English city", shows("Leeds"))
        val height = heroHeight()

        choose(Lang.AR)
        until { shows("المغرب والعشاء") && shows("ليدز") }
        assertTrue("no English left behind", !shows("Leeds") && !shows("Maghrib"))
        assertEquals("the clock card keeps its height", height, heroHeight())

        choose(Lang.EN)
        until { shows("Leeds") }
        assertTrue(!shows("ليدز"))
        assertSame("never recreated", activity, rule.activity)
    }

    @Test
    fun fiveQuickSwitchesEndOnTheLastOne() {
        until { has("countdown") }
        val activity = rule.activity
        listOf(Lang.AR, Lang.EN, Lang.AR, Lang.EN, Lang.AR).forEach(::choose)
        until { shows("المغرب والعشاء") && runBlocking { rule.activity.let { (it.application as DailyLifeApp).container.settings.settings.first().lang } } == Lang.AR }
        assertSame(activity, rule.activity)
        assertEquals(1, rule.onAllNodes(hasTestTag("countdown")).fetchSemanticsNodes().size)
    }

    @Test
    fun keepsTheTabAndTheScrollPosition() {
        until { has("countdown") }
        rule.onNodeWithTag("gaming").performScrollTo()
        rule.waitForIdle()
        fun scroll() = rule.onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrElseNullable(SemanticsProperties.VerticalScrollAxisRange) { null }?.value?.invoke() }.max()
        val before = scroll()
        assertTrue(before > 0)
        val language = requireNotNull(rule.activity.languageForTest)
        rule.runOnIdle { language.choose(Lang.AR) }
        until { shows("المغرب والعشاء") }
        assertEquals(before, scroll(), 1f)
        assertTrue(rule.onNodeWithTag("tab_today").fetchSemanticsNode().config[SemanticsProperties.Selected])
    }
}
