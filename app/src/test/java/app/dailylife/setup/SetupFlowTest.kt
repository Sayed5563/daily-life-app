package app.dailylife.setup

import app.dailylife.HANG_GUARD_MS
import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Goal
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.Lang
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SetupTestApp::class, qualifiers = "w412dp-h915dp")
class SetupFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<Application>() as DailyLifeApp

    private fun allowLocation() = shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Waits for the control, scrolls it into view (the test screen is small) and taps it. */
    private fun tap(tag: String, scroll: Boolean = false) {
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags(tag) }
        if (scroll) rule.onNodeWithTag(tag).performScrollTo()
        rule.onNodeWithTag(tag).performClick()
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllTags(tag: String) =
        onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun fullFlowSavesEverything() {
        allowLocation()
        tap("lang_ar")
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("place_name") }
        rule.onNodeWithTag("place_name").assertTextEquals("Leeds")
        tap("continue")
        tap("goal_GET_FIT", scroll = true)
        tap("goal_SAVE_MONEY", scroll = true)
        tap("continue")
        tap("day_student", scroll = true)
        tap("busy_FRIDAY", scroll = true)
        tap("continue")
        tap("level_HARD", scroll = true)
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("app_com.google.android.youtube") }
        tap("continue")
        tap("perm_later", scroll = true)
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("plan_programme") }
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("countdown") }

        val s = runBlocking { app.container.settings.settings.first() }
        assertEquals(Lang.AR, s.lang)
        assertEquals("Leeds", s.place?.name)
        assertEquals(DayTemplate.WEEKEND, s.week[DayOfWeek.SATURDAY])
        assertEquals(setOf("com.google.android.youtube"), s.lock.lockedPackages)
        assertTrue(s.setupDone)
        assertEquals(DayTemplate.STUDENT, s.week[DayOfWeek.THURSDAY])
        assertEquals(DayTemplate.WEEKEND, s.week[DayOfWeek.FRIDAY])
        assertEquals(listOf(Goal.GET_FIT, Goal.SAVE_MONEY), s.goals)
        assertEquals("money-basics", s.pathPick?.pathId)
        val run = runBlocking { app.container.programmes.active().first() }.single()
        assertEquals("get-fit" to Level.HARD, run.programme.id to run.level)
    }

    @Test
    fun everythingSkippedStillOpensTheAppAndStartsNothing() {
        allowLocation()
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("place_name") }
        tap("continue")
        listOf("goal_GET_FIT", "day_student", "level_EASY").forEach {
            rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags(it) }
            tap("skip")
        }
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("app_com.google.android.youtube") }
        tap("continue")
        tap("perm_later", scroll = true)
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("plan_programme") }
        tap("skip")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("countdown") }

        val s = runBlocking { app.container.settings.settings.first() }
        assertTrue(s.setupDone)
        assertTrue(s.goals.isEmpty())
        assertEquals(null, s.level)
        assertEquals(null, s.pathPick)
        assertEquals(DayTemplate.STUDENT, s.week[DayOfWeek.MONDAY])
        assertTrue(runBlocking { app.container.programmes.active().first() }.isEmpty())
    }

    @Test
    fun previewShowsPrayerTimes() {
        allowLocation()
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("time_fajr") }
        val day = PrayerSchedule.day(LocalDate.now(TestClock.withZone(Leeds.zone)), Leeds.coordinates, Leeds.zone)
        val hhmm = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        rule.onNodeWithTag("time_fajr").assertTextEquals(day[PrayerSlot.FAJR].start.format(hhmm))
        rule.onNodeWithTag("time_dhuhr_asr").assertTextEquals(day[PrayerSlot.DHUHR_ASR].start.format(hhmm))
        rule.onNodeWithTag("time_maghrib_isha").assertTextEquals(day[PrayerSlot.MAGHRIB_ISHA].start.format(hhmm))
        rule.onNodeWithTag("continue").assertIsEnabled()
    }

    @Test
    fun unknownTypedCityStaysOnStep() {
        allowLocation()
        tap("continue")
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("place_name") }
        tap("change_city", scroll = true)
        rule.onNodeWithTag("continue").assertIsNotEnabled()
        rule.onNodeWithTag("city_field").performTextInput("Xyzzy")
        tap("city_search", scroll = true)
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllTags("city_not_found") }
        rule.onNodeWithTag("continue").assertIsNotEnabled()
    }

    @Test
    fun browsersNotOffered() {
        val pm = app.packageManager
        val shadow = shadowOf(pm)
        fun resolve(pkg: String, label: String) = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Main"
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
            nonLocalizedLabel = label
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        listOf(
            resolve("com.android.chrome", "Chrome"),
            resolve("com.google.android.youtube", "YouTube"),
            resolve("com.android.settings", "Settings"),
        ).forEach { shadow.addResolveInfoForIntent(launcher, it) }
        shadow.addResolveInfoForIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")),
            resolve("com.android.chrome", "Chrome"),
        )

        val apps = lockableApps(pm)
        assertEquals(listOf("YouTube"), apps.map { it.label })
        assertFalse(apps.any { it.pkg == "com.android.chrome" })
    }
}
