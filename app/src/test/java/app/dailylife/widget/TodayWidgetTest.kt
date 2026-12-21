package app.dailylife.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import app.dailylife.alarm.LiveTestApp
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.PrayerMark
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xhdpi", application = LiveTestApp::class)
class TodayWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<LiveTestApp>()
    private val c get() = app.container
    private val today = LocalDate.of(2027, 3, 20)

    @Before
    fun setUp() = runBlocking {
        c.settings.update {
            it.copy(place = Place("Leeds", Coordinates(53.8008, -1.5491), ZoneId.of("Europe/London"), mapOf(Lang.EN to "Leeds", Lang.AR to "ليدز")))
        }
        Unit
    }

    private fun data() = runBlocking { loadWidgetData(c) }
    private fun marks() = runBlocking { c.logs.logs(today, today).first().prayers }

    private fun views(root: View): List<View> =
        listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { views(root.getChildAt(it)) } else emptyList()

    private fun render(w: Int, h: Int, name: String): View = runBlocking {
        TodayWidget.show(c)
        val remote = TodayWidget().compose(app, size = DpSize(w.dp, h.dp))
        val parent = FrameLayout(app)
        val view = remote.apply(app, parent)
        parent.addView(view)
        val px = { dp: Int -> (dp * app.resources.displayMetrics.density).toInt() }
        parent.measure(View.MeasureSpec.makeMeasureSpec(px(w), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(h), View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, px(w), px(h))
        val picture = Bitmap.createBitmap(px(w), px(h), Bitmap.Config.ARGB_8888)
        parent.draw(Canvas(picture))
        File("build/widget").apply { mkdirs() }.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        parent
    }

    private fun left(root: View, text: String): Int {
        val view = views(root).filterIsInstance<TextView>().first { it.text.toString() == text }
        return android.graphics.Rect().also { (root as ViewGroup).offsetDescendantRectToMyCoords(view, it) }.left
    }

    private fun texts(root: View) = views(root).filterIsInstance<TextView>().filter { it !is Chronometer }.map { it.text.toString() }

    @Test
    fun aTickHereIsTheAppsOwnMarkAndCanBeTakenBack() = runBlocking {
        // 13:00: Dhuhr has begun, Fajr's time is over, Maghrib has not begun.
        assertEquals(listOf(false, true, false), data().prayers.map { it.canTick })
        togglePrayer(c, today, PrayerSlot.DHUHR_ASR)
        assertEquals(listOf(PrayerMark(today, PrayerSlot.DHUHR_ASR, true)), marks())
        assertTrue(data().prayers[1].done)
        togglePrayer(c, today, PrayerSlot.DHUHR_ASR)
        assertEquals(emptyList<PrayerMark>(), marks())
        // Not begun, or late (the app asks "on time?"), or a widget left from yesterday: nothing is written.
        togglePrayer(c, today, PrayerSlot.MAGHRIB_ISHA)
        togglePrayer(c, today, PrayerSlot.FAJR)
        togglePrayer(c, today.minusDays(1), PrayerSlot.DHUHR_ASR)
        assertEquals(emptyList<PrayerMark>(), marks())
    }

    @Test
    fun followsTheDayAndTheLastPrayer() {
        assertEquals(PrayerSlot.MAGHRIB_ISHA, data().next!!.slot)
        assertEquals(listOf(false, false, true), data().prayers.map { it.isNext })
        app.clock.advance(Duration.ofHours(8))
        assertEquals(PrayerSlot.FAJR, data().next!!.slot)
        assertTrue("tomorrow's Fajr is not in today's row", data().prayers.none { it.isNext })
        app.clock.advance(Duration.ofHours(4))
        assertEquals(today.plusDays(1), data().date)
    }

    @Test
    fun everySizeKeepsTheCountdownAndTheListGoesFirst() {
        val tiny = render(130, 56, "tiny_en")
        val small = render(160, 100, "small_en")
        val medium = render(330, 160, "medium_en")
        val large = render(330, 330, "large_en")
        for (v in listOf(tiny, small, medium, large)) {
            val clock = views(v).filterIsInstance<Chronometer>().single()
            assertTrue(clock.isCountDown)
            assertTrue(clock.height > 0 && clock.width > 0)
        }
        assertFalse(texts(small).contains("Fajr"))
        assertTrue(texts(medium).containsAll(listOf("Fajr", "Dhuhr & Asr", "Maghrib & Isha")))
        assertFalse(texts(medium).contains("Start · 15 min"))
        assertTrue(texts(large).contains("Start · 15 min"))
    }

    @Test
    fun arabicIsRightToLeftOnAnEnglishPhone() {
        runBlocking { c.settings.update { it.copy(lang = Lang.AR) }; togglePrayer(c, today, PrayerSlot.DHUHR_ASR) }
        val large = render(330, 330, "large_ar")
        render(160, 100, "small_ar")
        assertTrue(texts(large).contains("الفجر"))
        assertTrue("Fajr comes first, on the right", left(large, "الفجر") > left(large, "الظهر والعصر"))
        assertTrue("the start button is on the left", left(large, "ابدأ · ١٥ دقيقة") < left(large, "التحدي اليومي"))
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun englishIsLeftToRightOnAnArabicPhone() {
        val v = render(330, 330, "large_en_on_ar")
        assertTrue(left(v, "Fajr") < left(v, "Dhuhr & Asr"))
        assertTrue(left(v, "Daily challenge") < left(v, "Start · 15 min"))
    }

    @Test
    fun withoutACityItSaysSo() {
        runBlocking { c.settings.update { it.copy(place = null) } }
        val v = render(330, 160, "no_city")
        assertEquals(listOf("Open the app and choose your city"), texts(v))
        assertTrue(views(v).none { it is Chronometer })
    }

    @Test
    fun aRunningChallengeCountsDown() {
        c.challengeSession.start(today)
        assertEquals(2, views(render(330, 330, "large_running")).filterIsInstance<Chronometer>().size)
    }

    @Test
    fun isInThePhonesWidgetListUnderTheAppsName() {
        @Suppress("DEPRECATION")
        val info = app.packageManager.queryBroadcastReceivers(android.content.Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(app.packageName), android.content.pm.PackageManager.GET_META_DATA)
            .single { it.activityInfo.name == TodayWidgetReceiver::class.java.name }.activityInfo
        assertTrue(info.exported)
        val provider = info.metaData.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER)
        app.resources.getXml(provider).use { assertNotNull(it) }
        assertEquals("Daily Life", info.applicationInfo.loadLabel(app.packageManager).toString())
    }

    @Test
    fun noWidgetMeansNoWork() = runBlocking {
        assertFalse(TodayWidget.refresh(app as Context, c))
    }
}
