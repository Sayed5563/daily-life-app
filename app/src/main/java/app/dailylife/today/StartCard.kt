package app.dailylife.today

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.wake.startOfDay
import app.dailylife.save.lookPrefs
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.rememberHaptic
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherSun
import app.dailylife.ui.nav.FeatherX
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnAccent
import app.dailylife.ui.theme.cardTitle
import app.dailylife.wake.WakeAlarms
import app.dailylife.wake.rememberNow
import java.time.ZoneId

private const val CLOSED = "start_closed"

/** Whether the start of the day is on show, and how to put it away until tomorrow. */
class StartOfDay(val on: Boolean, val close: () -> Unit)

/** From stopping a morning alarm until noon, unless the user closed it. */
@Composable
internal fun rememberStartOfDay(wake: WakeAlarms): StartOfDay {
    val prefs = LocalContext.current.applicationContext.lookPrefs
    val history by wake.settings.history.collectAsState()
    val now = rememberNow(wake)
    var closed by remember { mutableLongStateOf(prefs.getLong(CLOSED, Long.MIN_VALUE)) }
    val today = now.atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    val on = remember(history, now, closed) { closed != today && startOfDay(history, now, ZoneId.systemDefault()) }
    return StartOfDay(on) {
        prefs.edit().putLong(CLOSED, today).apply()
        closed = today
    }
}

@Composable
internal fun StartTop(onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconCircle(FeatherSun, Area.READING, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.wake_morning), style = MaterialTheme.typography.cardTitle, color = Ink)
            Text(stringResource(R.string.start_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        val label = stringResource(R.string.start_close)
        Box(
            Modifier.tap(onClose, role = Role.Button, focusShape = CircleShape).size(48.dp).semantics { contentDescription = label }.testTag("start_close"),
            contentAlignment = Alignment.Center,
        ) { Icon(FeatherX, null, tint = InkMuted, modifier = Modifier.size(18.dp)) }
    }
}

/** Fajr while it is not ticked; after that, the prayer that comes next. */
@Composable
internal fun StartPrayer(vm: TodayViewModel, ui: TodayUi) {
    val fajr = ui.prayers[PrayerSlot.FAJR]
    val open = PrayerSlot.FAJR !in ui.prayed
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag("start_prayer"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconCircle(FeatherMoon, Area.PRAYER, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(slotName(if (open) PrayerSlot.FAJR else ui.next.slot), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            val text = when {
                !open -> stringResource(R.string.start_next, ui.next.at.format(Clock24))
                ui.now.isBefore(fajr.start) -> stringResource(R.string.start_next, fajr.start.format(Clock24))
                ui.now.isBefore(fajr.end) -> stringResource(R.string.start_until, fajr.end.format(Clock24))
                else -> stringResource(R.string.start_not_ticked)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("start_prayer_text"))
        }
        if (open && !ui.now.isBefore(fajr.start)) {
            SecondaryPill(stringResource(R.string.start_prayed), Area.PRAYER, { vm.onPrayerTap(PrayerSlot.FAJR) }, Modifier.testTag("start_prayed"), haptic = true)
        }
    }
}

/** All prayers and the whole list are done. */
internal val TodayUi.complete: Boolean get() = PrayerSlot.entries.all { it in prayed } && things.all { it.id in done }

/** A quiet word when the day is complete. It moves only when that happens in front of the user, not each time Today opens. */
@Composable
internal fun DayComplete(complete: Boolean) {
    var before by rememberSaveable { mutableStateOf(complete) }
    val motion = LocalMotion.current
    val haptic = rememberHaptic()
    val ring = remember { Animatable(1f) }
    LaunchedEffect(complete) {
        if (complete && !before) {
            haptic.done()
            if (!motion.reduced) {
                ring.snapTo(0f)
                ring.animateTo(1f, tween(RING_MS, easing = Motion.EaseOut))
            }
        }
        before = complete
    }
    Reveal(complete) {
        AppCard(Modifier.fillMaxWidth().testTag("day_complete")) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    val color = Accent
                    Canvas(Modifier.size(28.dp)) {
                        val at = ring.value
                        if (at < 1f) repeat(2) { i ->
                            val part = (at * 1.4f - i * 0.4f).coerceIn(0f, 1f)
                            drawCircle(color, size.minDimension / 2 * (1f + 1.6f * part), alpha = (1f - part) * 0.6f, style = Stroke(2.dp.toPx()))
                        }
                    }
                    // Not ticked for a moment first, so the tick is seen being drawn.
                    CheckCircle(ring.value > 0.1f, Accent, OnAccent, InkMuted)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.day_complete), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Ink)
                    Text(stringResource(R.string.day_complete_sub), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                }
            }
        }
    }
}

/** Longer than anything else that moves, and it happens once a day. */
private const val RING_MS = 900
