package app.dailylife.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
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
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.ui.inLanguage
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow

/** The home-screen widget: the next prayer counting down, and when there is room today's prayers and the challenge. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(TINY, SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as DailyLifeApp).container
        // The process may have just been started for this.
        if (state.value == null) state.value = loadWidgetData(container)
        provideContent {
            val data by state.collectAsState()
            data?.let { Content(context.inLanguage(it.lang), it) }
        }
    }

    companion object {
        internal val TINY = DpSize(110.dp, 40.dp)
        internal val SMALL = DpSize(110.dp, 84.dp)
        internal val MEDIUM = DpSize(250.dp, 132.dp)
        internal val LARGE = DpSize(250.dp, 250.dp)

        /** What every widget on the screen shows; a widget already on screen follows it. */
        private val state = MutableStateFlow<WidgetData?>(null)

        /** Redraws the widgets; false when there are none, so nothing needs planning for them. */
        suspend fun refresh(context: Context, container: AppContainer): Boolean {
            val app = context.applicationContext
            val ids = AppWidgetManager.getInstance(app)?.getAppWidgetIds(ComponentName(app, TodayWidgetReceiver::class.java))
            if (ids == null || ids.isEmpty()) return false
            show(container)
            TodayWidget().updateAll(app)
            return true
        }

        internal suspend fun show(container: AppContainer) { state.value = loadWidgetData(container) }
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

private val SLOT = ActionParameters.Key<String>("slot")
private val DATE = ActionParameters.Key<String>("date")

/** A tap on a prayer's circle: the same mark the app makes. */
class TickPrayer : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slot = parameters[SLOT]?.let { PrayerSlot.valueOf(it) } ?: return
        val date = parameters[DATE]?.let { LocalDate.parse(it) } ?: return
        val app = context.applicationContext as DailyLifeApp
        togglePrayer(app.container, date, slot)
        app.refreshOutsideNow()
    }
}

class StartChallenge : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val date = parameters[DATE]?.let { LocalDate.parse(it) } ?: return
        val app = context.applicationContext as DailyLifeApp
        app.container.challengeSession.start(date)
        app.refreshOutsideNow()
    }
}

private val OpenToday
    @Composable get() = actionStartActivity(
        Intent(androidx.glance.LocalContext.current, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    )

private fun style(size: TextUnit, light: Boolean = true, flipped: Boolean = false, align: TextAlign = if (flipped) TextAlign.End else TextAlign.Start) = TextStyle(
    color = ColorProvider(if (light) OnHero else Sand), fontSize = size,
    textAlign = align,
)

/**
 * [texts] speaks the app's language. Glance lays rows out in the phone's direction, which may be the other one: then
 * [flipped] rows are built in reverse, so the widget always reads the way the app does.
 */
@Composable
internal fun Content(texts: Context, data: WidgetData) {
    val phoneRtl = androidx.glance.LocalContext.current.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val flipped = phoneRtl != (data.lang == Lang.AR)
    val size = LocalSize.current
    val tiny = size.height < TodayWidget.SMALL.height
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_background)).clickable(OpenToday)
            .padding(horizontal = 14.dp, vertical = if (tiny) 4.dp else 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val next = data.next
        when {
            next == null -> Text(texts.getString(R.string.widget_no_place), GlanceModifier.fillMaxWidth(), style(14.sp, flipped = flipped))
            // The list goes first when room is short; the countdown never does.
            size.width < TodayWidget.MEDIUM.width || size.height < TodayWidget.MEDIUM.height ->
                Header(texts, data, next, wide = false, tiny = tiny)
            else -> Column(GlanceModifier.fillMaxSize()) {
                Header(texts, data, next, wide = true)
                Spacer(GlanceModifier.height(8.dp))
                Prayers(texts, data, flipped, GlanceModifier.fillMaxWidth().defaultWeight())
                if (size.height >= TodayWidget.LARGE.height) {
                    Spacer(GlanceModifier.height(10.dp))
                    ChallengeRow(texts, data, flipped)
                }
            }
        }
    }
}

/**
 * The next prayer and its clock: beside each other when [wide], else on top of each other ([tiny] leaves the time out).
 * The clock is a system Chronometer: the launcher counts the seconds itself, so the app sleeps between prayers.
 */
@Composable
private fun Header(texts: Context, data: WidgetData, next: WidgetData.Next, wide: Boolean, tiny: Boolean = false) {
    val rtl = data.lang == Lang.AR
    val layout = when {
        wide -> if (rtl) R.layout.widget_header_wide_rtl else R.layout.widget_header_wide_ltr
        else -> if (rtl) R.layout.widget_header_narrow_rtl else R.layout.widget_header_narrow_ltr
    }
    val views = RemoteViews(texts.packageName, layout).apply {
        setTextViewText(R.id.widget_name, Notifications.slotName(texts, next.slot))
        setTextViewText(R.id.widget_time, "${next.time} · ${data.city}")
        setViewVisibility(R.id.widget_time, if (tiny) View.GONE else View.VISIBLE)
        countDown(next.remainingMillis())
    }
    // Left to itself this view takes all the height there is; text grows with the phone's text size, so the row does too.
    val width = GlanceModifier.fillMaxWidth()
    AndroidRemoteViews(views, if (wide) width.height((44 * texts.resources.configuration.fontScale).dp) else width)
}

private fun RemoteViews.countDown(millis: Long) {
    setChronometerCountDown(R.id.widget_clock, true)
    setChronometer(R.id.widget_clock, SystemClock.elapsedRealtime() + millis, null, true)
}

@Composable
private fun Prayers(texts: Context, data: WidgetData, flipped: Boolean, modifier: GlanceModifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        (if (flipped) data.prayers.asReversed() else data.prayers).forEachIndexed { i, p ->
            if (i > 0) Spacer(GlanceModifier.width(8.dp))
            val name = Notifications.slotName(texts, p.slot)
            // Each prayer is one big touch area: its whole third of the row.
            val tap = if (p.canTick) {
                actionRunCallback<TickPrayer>(actionParametersOf(SLOT to p.slot.name, DATE to data.date.toString()))
            } else {
                OpenToday
            }
            Column(
                GlanceModifier.defaultWeight().fillMaxHeight()
                    .let { if (p.isNext) it.background(ImageProvider(R.drawable.widget_next)) else it }
                    .clickable(tap)
                    .semantics { contentDescription = texts.getString(if (p.done) R.string.widget_prayed else R.string.widget_not_prayed, name) },
                verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    ImageProvider(if (p.done) R.drawable.widget_tick_on else R.drawable.widget_tick_off), null,
                    GlanceModifier.size(22.dp),
                )
                Text(name, style = style(11.sp, align = TextAlign.Center), maxLines = 1)
                Text(p.time, style = style(12.sp, light = false, align = TextAlign.Center), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChallengeRow(texts: Context, data: WidgetData, flipped: Boolean) {
    val c = data.challenge
    val left = c.remainingMillis()
    val control = !c.done && (left == null || left > 0)
    Row(GlanceModifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (control && flipped) {
            ChallengeControl(texts, data, left)
            Spacer(GlanceModifier.width(10.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            Text(
                texts.getString(if (c.done) R.string.challenge_done_row else R.string.challenge_title), GlanceModifier.fillMaxWidth(),
                style(12.sp, light = false, flipped = flipped), maxLines = 1,
            )
            // The marks keep the full stop on the sentence's own side, whatever the phone's direction.
            val mark = if (data.lang == Lang.AR) '\u200F' else '\u200E'
            Text("$mark${c.text}$mark", GlanceModifier.fillMaxWidth(), style(14.sp, flipped = flipped), maxLines = 2)
        }
        if (control && !flipped) {
            Spacer(GlanceModifier.width(10.dp))
            ChallengeControl(texts, data, left)
        }
    }
}

/** The start button, or the running timer in its place. */
@Composable
private fun ChallengeControl(texts: Context, data: WidgetData, left: Long?) {
    if (left != null) {
        AndroidRemoteViews(RemoteViews(texts.packageName, R.layout.widget_clock).apply { countDown(left) }, GlanceModifier.width(72.dp).height(28.dp))
        return
    }
    Box(
        GlanceModifier.height(48.dp).background(ImageProvider(R.drawable.widget_button)).padding(horizontal = 14.dp)
            .clickable(actionRunCallback<StartChallenge>(actionParametersOf(DATE to data.date.toString()))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texts.getString(R.string.challenge_start),
            style = TextStyle(color = ColorProvider(Slate), fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1,
        )
    }
}
