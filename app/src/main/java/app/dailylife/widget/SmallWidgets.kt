package app.dailylife.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.UserManagerCompat
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.action.clickable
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
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.save.savedDesign
import app.dailylife.ui.inLanguage
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.Paint
import app.dailylife.wake.WakeTime
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle as DayStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** What the two small widgets show. [alarm]: when the next alarm really rings, or null. */
internal data class SmallData(val lang: Lang, val paint: Paint, val alarm: Instant?, val name: String, val run: Boolean, val focus: Boolean)

internal object SmallWidgets {
    val state = MutableStateFlow<SmallData?>(null)

    suspend fun read(context: Context, container: AppContainer): SmallData {
        val s = container.settings.settings.first()
        val next = container.wake.next()
        return SmallData(s.lang, context.savedDesign().paint, next?.second, next?.first?.name.orEmpty(), s.shows(Feature.RUNNING), s.shows(Feature.FOCUS)).also { state.value = it }
    }

    /** Draws those that are on the screen again. Never throws: an alarm must not depend on a picture of it. */
    suspend fun refresh(context: Context, container: AppContainer) {
        val app = context.applicationContext
        try {
            if (!UserManagerCompat.isUserUnlocked(app)) return
            val manager = AppWidgetManager.getInstance(app) ?: return
            fun on(c: Class<*>) = manager.getAppWidgetIds(ComponentName(app, c))?.isNotEmpty() == true
            val alarm = on(AlarmWidgetReceiver::class.java)
            val start = on(StartWidgetReceiver::class.java)
            if (!alarm && !start) return
            read(app, container)
            if (alarm) AlarmWidget().updateAll(app)
            if (start) StartWidget().updateAll(app)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SmallWidgets", "Not drawn", e)
        }
    }
}

private suspend fun GlanceAppWidget.show(context: Context, content: @Composable (Context, SmallData) -> Unit): Nothing {
    SmallWidgets.read(context, (context.applicationContext as DailyLifeApp).container)
    provideContent {
        val data by SmallWidgets.state.collectAsState()
        data?.let { content(context.inLanguage(it.lang), it) }
    }
}

/** The next alarm: the day, the time and its name. The day is written by its name, so nothing is wrong after midnight. */
class AlarmWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = show(context) { texts, data -> AlarmContent(texts, data) }
}

/** Two buttons: today's run, and focus. */
class StartWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = show(context) { texts, data -> StartContent(texts, data) }
}

class AlarmWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = AlarmWidget() }
class StartWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StartWidget() }

@Composable
private fun open(route: String) = actionStartActivity(
    Intent(androidx.glance.LocalContext.current, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra(Notifications.EXTRA_ROUTE, route),
)

@Composable
private fun white(size: Int, bold: Boolean = false, align: TextAlign = TextAlign.Center): TextStyle {
    val scale = androidx.glance.LocalContext.current.resources.configuration.fontScale
    // The box does not grow with the phone's text size, so the text only a little.
    return TextStyle(ColorProvider(OnHero), (size * scale.coerceIn(0.85f, 1.15f) / scale).sp, if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align)
}

private fun GlanceModifier.card(paint: Paint) =
    background(ImageProvider(R.drawable.widget_background), colorFilter = if (paint == Paint.ORANGE) null else ColorFilter.tint(ColorProvider(paint.fill)))

@Composable
internal fun AlarmContent(texts: Context, data: SmallData) {
    val at = data.alarm?.atZone(ZoneId.systemDefault())
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().card(data.paint).clickable(open(Notifications.ROUTE_WAKE)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (at == null) Text(texts.getString(R.string.wake_none_set), style = white(14)) else {
            Text(at.dayOfWeek.getDisplayName(DayStyle.FULL, texts.resources.configuration.locales[0]), style = white(13), maxLines = 1)
            Text(at.toLocalTime().format(WakeTime), style = white(28, bold = true), maxLines = 1)
            if (data.name.isNotBlank()) Text(data.name, style = white(12), maxLines = 1)
        }
    }
}

@Composable
internal fun StartContent(texts: Context, data: SmallData) {
    val phoneRtl = androidx.glance.LocalContext.current.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val buttons = listOfNotNull(
        Triple(R.drawable.widget_run, R.string.widget_run, Notifications.ROUTE_RUN_START).takeIf { data.run },
        Triple(R.drawable.widget_focus, R.string.widget_focus, Notifications.ROUTE_FOCUS_START).takeIf { data.focus },
    ).let { if (phoneRtl != (data.lang == Lang.AR)) it.asReversed() else it }
    Row(GlanceModifier.fillMaxSize().appWidgetBackground()) {
        if (buttons.isEmpty()) Box(GlanceModifier.fillMaxSize().card(data.paint).clickable(open("today")), contentAlignment = Alignment.Center) {
            Text(texts.getString(R.string.app_name), style = white(14))
        }
        buttons.forEachIndexed { i, (icon, text, route) ->
            if (i > 0) Spacer(GlanceModifier.width(8.dp))
            StartButton(icon, texts.getString(text), GlanceModifier.defaultWeight().fillMaxHeight().card(data.paint).clickable(open(route)))
        }
    }
}

@Composable
private fun StartButton(@DrawableRes icon: Int, text: String, modifier: GlanceModifier) =
    Column(modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(ImageProvider(icon), null, GlanceModifier.size(26.dp))
        Spacer(GlanceModifier.height(4.dp))
        Text(text, GlanceModifier.fillMaxWidth(), white(13, bold = true), maxLines = 1)
    }
