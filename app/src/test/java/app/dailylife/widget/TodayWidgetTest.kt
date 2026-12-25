package app.dailylife.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import app.dailylife.R
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.LiveTestApp
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.ui.theme.Paint
import java.io.File
import java.time.Duration
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "xhdpi", application = LiveTestApp::class)
class TodayWidgetTest {
    private val app = ApplicationProvider.getApplicationContext<LiveTestApp>()
    private val c get() = app.container

    @Before
    fun setUp() = runBlocking {
        c.settings.update {
            it.copy(place = Place("Leeds", Coordinates(53.8008, -1.5491), ZoneId.of("Europe/London"), mapOf(Lang.EN to "Leeds", Lang.AR to "ليدز")))
        }
        Unit
    }

    private fun data() = runBlocking { loadWidgetData(c) }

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
        return Rect().also { (root as ViewGroup).offsetDescendantRectToMyCoords(view, it) }.left
    }

    private fun texts(root: View) = views(root).filterIsInstance<TextView>().filter { it !is Chronometer }.map { it.text.toString() }

    private fun bar(root: View) = views(root).filterIsInstance<ProgressBar>().single()

    @Test
    fun followsTheDayAndTheLastPrayer() {
        assertEquals(PrayerSlot.MAGHRIB_ISHA, data().next!!.slot)
        assertEquals(listOf(false, false, true), data().prayers.map { it.isNext })
        app.clock.advance(Duration.ofHours(8))
        assertEquals(PrayerSlot.FAJR, data().next!!.slot)
        assertTrue("tomorrow's Fajr is not in today's row", data().prayers.none { it.isNext })
        val evening = data().next!!.progress()
        app.clock.advance(Duration.ofHours(4))
        assertEquals("still the same wait after midnight", PrayerSlot.FAJR, data().next!!.slot)
        assertTrue("the bar does not start again at midnight", data().next!!.progress() > evening)
    }

    @Test
    fun theBarFillsAndTheLastQuarterOfAnHourIsAnotherColour() {
        val start = data().next!!
        // 13:00: Dhuhr began 12:13, Maghrib is 18:39.
        assertEquals(47f / 386f, start.progress(), 0.01f)
        assertFalse(start.soon())
        assertEquals(app.clock.instant().plus(WidgetData.STEP), start.redrawAt())
        app.clock.advance(Duration.between(app.clock.instant(), start.at).minusMinutes(17))
        assertFalse(data().next!!.soon())
        assertEquals("the change of colour is on time", start.at.minus(WidgetData.SOON), data().next!!.redrawAt())
        app.clock.advance(Duration.ofMinutes(2))
        assertTrue(data().next!!.soon())
        assertEquals(app.clock.instant().plus(WidgetData.STEP), data().next!!.redrawAt())
        assertTrue(bar(render(330, 180, "big_soon")).progress > 900)
    }

    @Test
    fun whenOnlyTheTimeMovedOnItIsStillDrawnAgain() {
        val before = data()
        app.clock.advance(WidgetData.STEP)
        assertNotEquals(before, data())
        assertTrue(data().next!!.progress() > before.next!!.progress())
    }

    @Test
    fun everySizeKeepsTheCountdownInFull() {
        val tiny = render(130, 56, "tiny_en")
        val strip = render(330, 64, "strip_en")
        val small = render(120, 90, "small_en")
        val square = render(160, 170, "square_en")
        val wide = render(330, 120, "wide_en")
        val big = render(330, 180, "big_en")
        val times = render(330, 290, "times_en")
        for (v in listOf(tiny, strip, small, square, wide, big, times)) {
            val clock = views(v).filterIsInstance<Chronometer>().single()
            assertTrue(clock.isCountDown)
            val r = Rect().also { (v as ViewGroup).offsetDescendantRectToMyCoords(clock, it) }
            assertTrue("inside the widget", r.left >= 0 && r.top >= 0 && r.left + clock.width <= v.width && r.top + clock.height <= v.height)
            assertEquals("no digit is cut", 0, clock.layout.getEllipsisCount(0))
            assertTrue(clock.layout.getLineWidth(0) <= clock.width)
        }
        assertFalse(texts(big).contains("Fajr"))
        assertTrue(texts(times).containsAll(listOf("Fajr", "Dhuhr & Asr", "Maghrib & Isha", "Maghrib & Isha in", "at 18:39 in Leeds")))
    }

    @Test
    fun nothingInItCanBeTicked() {
        val v = render(330, 290, "times_en")
        assertEquals("the only tap opens the app", 1, views(v).count { it.hasOnClickListeners() })
    }

    @Test
    fun arabicIsRightToLeftOnAnEnglishPhone() {
        runBlocking { c.settings.update { it.copy(lang = Lang.AR) } }
        val times = render(330, 290, "times_ar")
        render(160, 170, "square_ar")
        render(330, 180, "big_ar")
        render(330, 64, "strip_ar")
        assertTrue(texts(times).contains("باقي على المغرب والعشاء"))
        assertTrue("Fajr comes first, on the right", left(times, "الفجر") > left(times, "الظهر والعصر"))
        // The bar fills from the right: its right end is brighter than its left.
        val drawn = Bitmap.createBitmap(bar(times).width, bar(times).height, Bitmap.Config.ARGB_8888).also { bar(times).draw(Canvas(it)) }
        val y = drawn.height / 2
        assertTrue(android.graphics.Color.alpha(drawn.getPixel(drawn.width - 8, y)) > android.graphics.Color.alpha(drawn.getPixel(8, y)))
    }

    @Test
    @Config(qualifiers = "+w360dp")
    fun bigPhoneTextStillFits() {
        app.resources.configuration.fontScale = 1.5f
        val v = render(330, 290, "times_large_text")
        for (t in views(v).filterIsInstance<TextView>()) {
            val r = Rect().also { (v as ViewGroup).offsetDescendantRectToMyCoords(t, it) }
            assertTrue("${t.text}", r.top + t.height <= v.height)
        }
    }

    @Test
    @Config(qualifiers = "+ar-ldrtl")
    fun englishIsLeftToRightOnAnArabicPhone() {
        val v = render(330, 290, "times_en_on_ar")
        assertTrue(left(v, "Fajr") < left(v, "Dhuhr & Asr"))
    }

    @Test
    fun withoutACityItSaysSo() {
        runBlocking { c.settings.update { it.copy(place = null) } }
        val v = render(330, 160, "no_city")
        assertEquals(listOf("Open the app and choose your city"), texts(v))
        assertTrue(views(v).none { it is Chronometer })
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

    private fun step() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.filter { shadowOf(it.operation).requestCode == AlarmScheduler.CODE_WIDGET }

    @Test
    fun aWidgetOnScreenPlansItsNextStepWithoutWakingThePhone() = runBlocking {
        // Listed as on screen without waking its receiver: that starts Glance's own background work, which cannot run here
        // and whose crash was blamed on whichever test came next.
        shadowOf(AppWidgetManager.getInstance(app)).addBoundWidget(
            1, AppWidgetProviderInfo().apply { provider = ComponentName(app, TodayWidgetReceiver::class.java) },
        )
        AlarmScheduler(app, c).rescheduleAll()
        val alarm = step().single()
        assertEquals(AlarmManager.RTC, alarm.type)
        assertEquals(app.clock.instant().plus(WidgetData.STEP).toEpochMilli(), alarm.triggerAtMs)
        app.clock.advance(WidgetData.STEP)
        assertTrue(AlarmScheduler(app, c).drawWidget())
        assertEquals(app.clock.instant().plus(WidgetData.STEP).toEpochMilli(), step().single().triggerAtMs)
    }

    @Test
    fun noWidgetMeansNoWork() = runBlocking {
        assertFalse(TodayWidget.refresh(app as Context, c))
        AlarmScheduler(app, c).rescheduleAll()
        assertTrue(step().isEmpty())
    }

    private fun small(lang: Lang, alarm: java.time.Instant?, name: String): Pair<View, View> = runBlocking {
        SmallWidgets.state.value = SmallData(lang, Paint.ORANGE, alarm, name, run = true, focus = true)
        val a = AlarmWidget().compose(app, size = DpSize(150.dp, 80.dp)).apply(app, FrameLayout(app))
        val b = StartWidget().compose(app, size = DpSize(150.dp, 80.dp)).apply(app, FrameLayout(app))
        a to b
    }

    @Test
    fun theSmallWidgetsShowTheNextAlarmAndTwoButtons() {
        runBlocking { c.settings.update { it.copy(lang = Lang.EN) } }
        c.wake.save(WakeAlarm(0, java.time.LocalTime.of(7, 0), "Up"))
        val data = runBlocking { SmallWidgets.read(app, c) }
        assertEquals(c.wake.next()!!.second, data.alarm)
        val (alarm, start) = small(Lang.EN, data.alarm, "Up")
        assertTrue(texts(alarm).toString(), "Up" in texts(alarm) && texts(alarm).any { it.endsWith("00") })
        assertEquals(listOf("Run", "Focus"), texts(start))
        c.wake.alarms.value.forEach { c.wake.delete(it.id) }
        assertEquals(null, runBlocking { SmallWidgets.read(app, c) }.alarm)
    }
}
