package app.dailylife.today

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.core.settings.Lang
import app.dailylife.learn.LearnFixture
import app.dailylife.learn.LearnTodayCard
import app.dailylife.ui.theme.DailyLifeTheme
import kotlinx.coroutines.runBlocking
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp")
class TodayLearnCardTest {
    @get:Rule
    val rule = createComposeRule()

    private val f = LearnFixture()
    private var opened: Pair<String, String>? = null

    @After
    fun tearDown() = f.close()

    private fun show() {
        f.await("learn ui") { f.learn.ui.value != null }
        rule.setContent { DailyLifeTheme(Lang.EN) { LearnTodayCard(f.learn, onOpen = { p, l -> opened = p to l }) } }
    }

    @Test
    fun todayCardOpensLesson() {
        show()
        val lesson = f.path.lessons[0]
        rule.onNodeWithTag("today_learn").assertTextContains("Today's lesson")
        rule.onNodeWithTag("today_learn").assertTextContains(lesson.title.en)
        rule.onNodeWithTag("today_learn").assertTextContains("${lesson.minutes} min")
        rule.onNodeWithTag("today_learn").performClick()
        assertEquals(f.path.id to lesson.id, opened)
    }

    @Test
    fun todayCardHiddenWhenDoneForToday() {
        runBlocking { f.learn.finishLesson(f.path.id, f.path.lessons[0].id, 3, emptyList()) }
        show()
        f.await("done for today") { f.learn.ui.value?.pick is app.dailylife.core.learn.TodayPick.DoneForToday }
        rule.waitForIdle()
        rule.onAllNodesWithTag("today_learn").assertCountEquals(0)
    }

    @Test
    fun todayCardReturnsAfterFourOnResume() {
        runBlocking { f.learn.finishLesson(f.path.id, f.path.lessons[0].id, 3, emptyList()) }
        f.await("done for today") { f.learn.ui.value?.pick is app.dailylife.core.learn.TodayPick.DoneForToday }
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }
        owner.registry.currentState = Lifecycle.State.STARTED
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                DailyLifeTheme(Lang.EN) { LearnTodayCard(f.learn, onOpen = { p, l -> opened = p to l }) }
            }
        }
        rule.onAllNodesWithTag("today_learn").assertCountEquals(0)
        // The phone slept through 04:00: no tick fired, only the app coming back to the front can refresh the day.
        f.clock.now = Instant.parse("2026-12-23T04:30:00Z")
        rule.runOnUiThread { owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME) }
        f.await("next lesson open") { f.learn.ui.value?.pick is app.dailylife.core.learn.TodayPick.Open }
        rule.waitForIdle()
        rule.onAllNodesWithTag("today_learn").assertCountEquals(1)
    }
}
