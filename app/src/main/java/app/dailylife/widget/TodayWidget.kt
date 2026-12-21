package app.dailylife.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

private fun style(size: TextUnit, light: Boolean = true, bold: Boolean = false, align: TextAlign = TextAlign.Start) = TextStyle(
    color = ColorProvider(if (light) OnHero else Sand), fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align,
)

/** [texts] speaks the app's language; the root layout has its direction, whatever the phone's own is. */
@Composable
internal fun Content(texts: Context, data: WidgetData) {
    val root = if (data.lang == Lang.AR) R.layout.widget_root_rtl else R.layout.widget_root_ltr
    val size = LocalSize.current
    val pad = if (size.height < TodayWidget.SMALL.height) 8.dp else 14.dp
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(ImageProvider(R.drawable.widget_background)).clickable(OpenToday),
    ) {
        AndroidRemoteViews(RemoteViews(texts.packageName, root), R.id.widget_root, GlanceModifier.fillMaxSize()) {
            Box(GlanceModifier.fillMaxSize().padding(pad), contentAlignment = Alignment.CenterStart) {
                val next = data.next
                when {
                    next == null -> Text(texts.getString(R.string.widget_no_place), style = style(14.sp))
                    size.width < TodayWidget.MEDIUM.width || size.height < TodayWidget.MEDIUM.height -> Small(texts, data, next, size.height < TodayWidget.SMALL.height)
                    else -> Column(GlanceModifier.fillMaxSize()) {
                        Header(texts, data, next)
                        Spacer(GlanceModifier.height(8.dp))
                        Prayers(texts, data, GlanceModifier.fillMaxWidth().defaultWeight())
                        if (size.height >= TodayWidget.LARGE.height) {
                            Spacer(GlanceModifier.height(10.dp))
                            ChallengeRow(texts, data)
                        }
                    }
                }
            }
        }
    }
}

/** The list goes first when room is short; the countdown never does. */
@Composable
private fun Small(texts: Context, data: WidgetData, next: WidgetData.Next, tiny: Boolean) {
    Column {
        Text(Notifications.slotName(texts, next.slot), style = style(13.sp, light = false), maxLines = 1)
        Countdown(texts, next.remainingMillis(), large = false)
        if (!tiny) Text("${next.time} · ${data.city}", style = style(12.sp, light = false), maxLines = 1)
    }
}

@Composable
private fun Header(texts: Context, data: WidgetData, next: WidgetData.Next) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(Notifications.slotName(texts, next.slot), style = style(16.sp, bold = true), maxLines = 1)
            Text("${next.time} · ${data.city}", style = style(12.sp, light = false), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        Countdown(texts, next.remainingMillis(), large = true)
    }
}

/** A system Chronometer: the launcher counts the seconds itself, so the app sleeps between prayers. */
@Composable
private fun Countdown(texts: Context, millis: Long, large: Boolean) {
    val clock = RemoteViews(texts.packageName, if (large) R.layout.widget_clock_large else R.layout.widget_clock_small).apply {
        setChronometerCountDown(R.id.widget_clock, true)
        setChronometer(R.id.widget_clock, android.os.SystemClock.elapsedRealtime() + millis, null, true)
    }
    AndroidRemoteViews(clock)
}

@Composable
private fun Prayers(texts: Context, data: WidgetData, modifier: GlanceModifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        data.prayers.forEachIndexed { i, p ->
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
private fun ChallengeRow(texts: Context, data: WidgetData) {
    val c = data.challenge
    Row(GlanceModifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.defaultWeight()) {
            Text(
                texts.getString(if (c.done) R.string.challenge_done_row else R.string.challenge_title),
                style = style(12.sp, light = false), maxLines = 1,
            )
            Text(c.text, style = style(14.sp), maxLines = 2)
        }
        val left = c.remainingMillis()
        if (!c.done && (left == null || left > 0)) {
            Spacer(GlanceModifier.width(10.dp))
            if (left != null) {
                Countdown(texts, left, large = false)
            } else {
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
        }
    }
}
