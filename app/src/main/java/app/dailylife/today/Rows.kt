package app.dailylife.today

import kotlin.math.sin
import kotlin.math.PI
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.theme.Area
import java.time.Duration
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** Pieces both Today (the dashboard) and Full day (the timeline) draw. */

internal val Clock24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** The running time limit as Today shows it: which block, and whole minutes left. */
data class ActiveLimitUi(val blockId: String, val minutesLeft: Int)

val LocalActiveLimit = compositionLocalOf<ActiveLimitUi?> { null }

internal fun activeLimitUi(session: TimeLimitSession?, ui: TodayUi): ActiveLimitUi? = session?.let {
    val left = Duration.between(ui.now.toInstant(), it.endsAt).toMillis().coerceAtLeast(0)
    ActiveLimitUi(it.blockId, ((left + 59_999) / 60_000).toInt())
}

@Composable
fun kindName(kind: BlockKind): String = stringResource(
    when (kind) {
        BlockKind.RUN -> R.string.kind_run
        BlockKind.SHOWER -> R.string.kind_shower
        BlockKind.STUDY -> R.string.kind_study
        BlockKind.WORK -> R.string.kind_work
        BlockKind.CLEANING -> R.string.kind_cleaning
        BlockKind.READING -> R.string.kind_reading
        BlockKind.GAMING -> R.string.kind_gaming
        BlockKind.FREE_TIME -> R.string.kind_free_time
        BlockKind.COOKING -> R.string.kind_cooking
        BlockKind.CENTRE -> R.string.kind_centre
        BlockKind.FRIENDS -> R.string.kind_friends
        BlockKind.NIGHT_READING -> R.string.kind_night_reading
        BlockKind.CUSTOM -> R.string.kind_custom
    },
)

@Composable
fun blockName(block: Block): String =
    if (block.kind == BlockKind.CUSTOM) block.customTitle ?: kindName(BlockKind.CUSTOM) else kindName(block.kind)

@Composable
fun slotName(slot: PrayerSlot): String = stringResource(
    when (slot) {
        PrayerSlot.FAJR -> R.string.slot_fajr
        PrayerSlot.DHUHR_ASR -> R.string.slot_dhuhr_asr
        PrayerSlot.MAGHRIB_ISHA -> R.string.slot_maghrib_isha
    },
)

@Composable
internal fun templateLabel(t: DayTemplate?): String = stringResource(
    when (t) {
        DayTemplate.STUDENT -> R.string.day_student
        DayTemplate.WORKER -> R.string.day_worker
        DayTemplate.WEEKEND -> R.string.day_weekend
        DayTemplate.EMPTY, null -> R.string.template_empty
    },
)

/** A full-width sheet action: black when [filled], otherwise tinted with the block's [area]. */
@Composable
internal fun SheetButton(label: String, tag: String, area: Area, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().testTag(tag)
    if (filled) PrimaryPill(label, onClick, modifier, enabled = enabled)
    else SecondaryPill(label, area, onClick, modifier, enabled = enabled)
}

/**
 * The round done circle: a filled disc with a tick when [checked], otherwise an empty ring. Ticking fills the disc with a
 * small pulse while the tick draws itself; unticking runs it backwards. At rest it looks exactly like the two drawings.
 */
@Composable
internal fun CheckCircle(checked: Boolean, fill: Color, tick: Color, ring: Color, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val at by animateFloatAsState(if (checked) 1f else 0f, motion.tween(Motion.SCREEN), label = "check")
    val line = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }
    Canvas(modifier.size(28.dp).graphicsLayer {
        // 1 -> 1.08 -> 1, only on the way in.
        val pulse = if (checked) 1f + 0.08f * sin(at * PI).toFloat() else 1f
        scaleX = pulse
        scaleY = pulse
    }) {
        val r = size.minDimension / 2
        if (at < 1f) drawCircle(ring, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
        if (at > 0f) {
            drawCircle(fill, r * (0.4f + 0.6f * at), alpha = (at * 2f).coerceAtMost(1f))
            // Feather's "check" on its 24-unit grid, drawn at 16 dp in the middle, starting from the short stroke.
            val u = 16.dp.toPx() / 24f
            val o = r - 12f * u
            line.reset()
            line.moveTo(o + 4f * u, o + 12f * u)
            line.lineTo(o + 9f * u, o + 17f * u)
            line.lineTo(o + 20f * u, o + 6f * u)
            measure.setPath(line, false)
            part.reset()
            measure.getSegment(0f, measure.length * at, part, true)
            drawPath(part, tick, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Ticks the view model once a second, but only while the screen is on show. */
@Composable
internal fun TodayTicker(vm: TodayViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.tick()
                delay(1_000)
            }
        }
    }
}

/** "Did you pray it on time?" — asked after a tap on a prayer whose slot has passed. */
@Composable
internal fun PrayerAskDialog(vm: TodayViewModel) {
    val ask by vm.askPrayer.collectAsState()
    if (ask == null) return
    AlertDialog(
        onDismissRequest = vm::dismissPrayerQuestion,
        title = { Text(stringResource(R.string.prayer_ask)) },
        confirmButton = {
            TextButton({ vm.answerPrayer(true) }, Modifier.testTag("prayer_yes")) { Text(stringResource(R.string.answer_yes)) }
        },
        dismissButton = {
            Row {
                TextButton({ vm.answerPrayer(false) }, Modifier.testTag("prayer_no")) { Text(stringResource(R.string.answer_no)) }
                TextButton(vm::dismissPrayerQuestion) { Text(stringResource(R.string.answer_cancel)) }
            }
        },
    )
}
