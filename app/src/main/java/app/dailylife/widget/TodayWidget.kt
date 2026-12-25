package app.dailylife.widget

import app.dailylife.save.savedDesign
import app.dailylife.ui.theme.Paint
import androidx.glance.ColorFilter
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.R
import app.dailylife.alarm.Notifications
import app.dailylife.core.settings.Lang
import app.dailylife.ui.inLanguage
import app.dailylife.ui.theme.OnHero
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow

/** The home-screen widget, only to look at: the next prayer counting down, and when there is room today's times. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(Sizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as DailyLifeApp).container
        // The process may have just been started for this.
        if (state.value == null) state.value = loadWidgetData(container, context.savedDesign().paint)
        provideContent {
            val data by state.collectAsState()
            data?.let { Content(context.inLanguage(it.lang), it) }
        }
    }

    companion object {
        /** A strip one row high, however wide. */
        internal val TINY = DpSize(110.dp, 40.dp)
        internal val STRIP = DpSize(250.dp, 40.dp)
        internal val SMALL = DpSize(110.dp, 84.dp)
        internal val SQUARE = DpSize(150.dp, 110.dp)
        internal val WIDE = DpSize(250.dp, 110.dp)
        internal val BIG = DpSize(250.dp, 150.dp)
        /** Room for today's times under the countdown. */
        internal val TIMES = DpSize(250.dp, 220.dp)
        private val Sizes = setOf(TINY, STRIP, SMALL, SQUARE, WIDE, BIG, TIMES)

        /** What every widget on the screen shows; a widget already on screen follows it. */
        private val state = MutableStateFlow<WidgetData?>(null)

        /** When a widget on screen should be drawn again to move its bar; null when no prayer is counted down to. */
        internal fun redrawAt(): Instant? = state.value?.next?.redrawAt()

        /** Redraws the widgets; false when there are none, so nothing needs planning for them. */
        suspend fun refresh(context: Context, container: AppContainer): Boolean {
            val app = context.applicationContext
            val ids = AppWidgetManager.getInstance(app)?.getAppWidgetIds(ComponentName(app, TodayWidgetReceiver::class.java))
            if (ids == null || ids.isEmpty()) return false
            show(container, app.savedDesign().paint)
            TodayWidget().updateAll(app)
            return true
        }

        internal suspend fun show(container: AppContainer, paint: Paint = Paint.ORANGE) { state.value = loadWidgetData(container, paint) }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // The first widget: from now on midnight is planned too.
        (context.applicationContext as DailyLifeApp).refreshOutside()
    }
}

private val OpenToday
    @Composable get() = actionStartActivity(
        Intent(androidx.glance.LocalContext.current, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )

/** The widget's box does not grow, so its text follows the phone's text size only a little way. */
private fun Context.textDp(size: Int): Float = size * resources.configuration.fontScale.coerceIn(0.85f, 1.15f)

/**
 * [texts] speaks the app's language. Glance lays rows out in the phone's direction, which may be the other one: then
 * [flipped] rows are built in reverse, so the widget always reads the way the app does.
 */
@Composable
internal fun Content(texts: Context, data: WidgetData) {
    val phoneRtl = androidx.glance.LocalContext.current.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val flipped = phoneRtl != (data.lang == Lang.AR)
    val size = LocalSize.current
    val next = data.next
    val background = if (next?.soon() == true) R.drawable.widget_background_soon else R.drawable.widget_background
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(background), colorFilter = if (next?.soon() == true || data.paint == Paint.ORANGE) null else ColorFilter.tint(ColorProvider(data.paint.fill))).clickable(OpenToday)
            .padding(horizontal = if (size.width < TodayWidget.WIDE.width) 14.dp else 18.dp, vertical = if (size.height < TodayWidget.SMALL.height) 4.dp else 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        when {
            next == null -> Text(
                texts.getString(R.string.widget_no_place), GlanceModifier.fillMaxWidth(),
                TextStyle(color = ColorProvider(OnHero), fontSize = 14.sp, textAlign = if (flipped) TextAlign.End else TextAlign.Start),
            )
            size.height >= TodayWidget.TIMES.height -> Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Countdown(texts, data, next, size, GlanceModifier.fillMaxWidth().height(128.dp))
                Spacer(GlanceModifier.height(12.dp))
                Times(texts, data, flipped)
            }
            else -> Countdown(texts, data, next, size, GlanceModifier.fillMaxSize())
        }
    }
}

/**
 * The next prayer, its clock, the bar and the time, as much of it as fits [size].
 * The clock is a system Chronometer: the launcher counts the seconds itself, so the app sleeps in between.
 */
@Composable
private fun Countdown(texts: Context, data: WidgetData, next: WidgetData.Next, size: DpSize, modifier: GlanceModifier) {
    val rtl = data.lang == Lang.AR
    val strip = size.height < TodayWidget.SMALL.height
    val wide = size.width >= TodayWidget.WIDE.width
    val layout = when {
        strip && wide -> if (rtl) R.layout.widget_strip_rtl else R.layout.widget_strip_ltr
        else -> if (rtl) R.layout.widget_countdown_rtl else R.layout.widget_countdown_ltr
    }
    val clock = when {
        strip -> if (wide) 30f else 20f
        !wide -> if (size.width < TodayWidget.SQUARE.width) 20f else 30f
        size.height < TodayWidget.BIG.height -> 40f
        else -> 56f
    }
    val name = Notifications.slotName(texts, next.slot)
    val views = RemoteViews(texts.packageName, layout).apply {
        // "in" needs the room the name leaves.
        setTextViewText(R.id.widget_name, if (wide) texts.getString(R.string.today_in, name) else name)
        setTextViewTextSize(R.id.widget_name, TypedValue.COMPLEX_UNIT_DIP, texts.textDp(if (size.height >= TodayWidget.BIG.height) 16 else 13))
        setTextViewText(R.id.widget_time, texts.getString(R.string.today_next_at, next.time, data.city))
        setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP, texts.textDp(if (size.height >= TodayWidget.BIG.height) 14 else 12))
        setViewVisibility(R.id.widget_time, if (size.height >= TodayWidget.SQUARE.height || (strip && wide)) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_bar, if (strip) View.GONE else View.VISIBLE)
        setProgressBar(R.id.widget_bar, 1000, (next.progress() * 1000).toInt(), false)
        setTextViewTextSize(R.id.widget_clock, TypedValue.COMPLEX_UNIT_DIP, clock)
        setChronometerCountDown(R.id.widget_clock, true)
        setChronometer(R.id.widget_clock, SystemClock.elapsedRealtime() + next.remainingMillis(), null, true)
    }
    AndroidRemoteViews(views, modifier)
}

/** Today's three times, only to read. */
@Composable
private fun Times(texts: Context, data: WidgetData, flipped: Boolean) {
    Row(GlanceModifier.fillMaxWidth()) {
        (if (flipped) data.prayers.asReversed() else data.prayers).forEachIndexed { i, p ->
            if (i > 0) Spacer(GlanceModifier.width(8.dp))
            Column(
                GlanceModifier.defaultWeight().padding(vertical = 8.dp)
                    .let { if (p.isNext) it.background(ImageProvider(R.drawable.widget_next)) else it },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The box is fixed here too: sp undone, the little growth of textDp kept.
                val scale = androidx.glance.LocalContext.current.resources.configuration.fontScale
                fun style(size: Int, bold: Boolean) = TextStyle(
                    color = ColorProvider(OnHero), fontSize = (texts.textDp(size) / scale).sp, textAlign = TextAlign.Center,
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                )
                Text(Notifications.slotName(texts, p.slot), style = style(12, false), maxLines = 1)
                Text(p.time, style = style(16, true), maxLines = 1)
            }
        }
    }
}
