package app.dailylife.today

import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.motion.RollingText
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.dailyLifeTypography
import app.dailylife.ui.theme.heroNumber
import java.time.Duration

internal fun countdown(d: Duration): String {
    val total = d.seconds.coerceAtLeast(0)
    return "%d:%02d:%02d".format(total / 3600, total / 60 % 60, total % 60)
}

/** 64 sp, but never wider than a small phone's card, however large the phone's own text is set. */
private val Typography.clock: TextStyle
    @Composable get() {
        val size = with(LocalDensity.current) { minOf(64f, 68.dp.toPx() / 1.sp.toPx()) }
        return heroNumber.copy(fontSize = size.sp, lineHeight = (size * 1.1f).sp)
    }

/** The only part of Today that changes every second: it alone reads the ticking state. */
@Composable
private fun Clock(vm: TodayViewModel, first: TodayUi, modifier: Modifier) {
    val state by vm.state.collectAsState()
    val ui = (state as? TodayState.Ready)?.ui ?: first
    RollingText(countdown(Duration.between(ui.now, ui.next.at)), MaterialTheme.typography.clock, OnHero, modifier)
}

/** As tall as the taller of the two languages, so switching never moves what is below. */
@Composable
private fun tallest(style: @Composable (Typography) -> TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val styles = Lang.entries.map { lang -> style(remember(lang) { dailyLifeTypography(lang) }) }
    return with(LocalDensity.current) { styles.maxOf { measurer.measure("0", it, maxLines = 1).size.height }.toDp() }
}

/** The app's first thing: the next prayer counting down, how far it is, and today's three prayers to tick. */
@Composable
internal fun NextPrayerCard(vm: TodayViewModel, ui: TodayUi, modifier: Modifier = Modifier) {
    HeroCard(Area.PRAYER, modifier.fillMaxWidth().testTag("today_hero")) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Line(stringResource(R.string.today_in, slotName(ui.next.slot)), OnHero) { it.titleMedium.copy(fontWeight = FontWeight.SemiBold) }
                // The Arabic font's line is far taller than its numbers: the same height for both, the rest is empty anyway.
                Box(Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.clock.lineHeight.toDp() }), contentAlignment = Alignment.CenterStart) {
                    Clock(vm, ui, Modifier.wrapContentHeight(unbounded = true).testTag("countdown"))
                }
                Line(stringResource(R.string.today_next_at, ui.next.at.format(Clock24), ui.placeName), PrayerPale) { it.bodyMedium }
            }
            val part by animateFloatAsState(ui.progress, LocalMotion.current.tween(Motion.COUNT), label = "progress")
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(OnHeroSoft)) {
                Box(Modifier.fillMaxWidth(part).fillMaxHeight().clip(CircleShape).background(OnHero))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrayerSlot.entries.forEach { PrayerTick(vm, ui, it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Line(text: String, color: androidx.compose.ui.graphics.Color, style: @Composable (Typography) -> TextStyle) {
    Box(Modifier.heightIn(min = tallest(style))) { Text(text, style = style(MaterialTheme.typography), color = color) }
}

@Composable
private fun PrayerTick(vm: TodayViewModel, ui: TodayUi, slot: PrayerSlot, modifier: Modifier) {
    val onTime = ui.prayed[slot]
    val available = !ui.now.isBefore(ui.prayers[slot].start)
    val name = slotName(slot)
    val state = stringResource(if (onTime != null) R.string.widget_prayed else R.string.widget_not_prayed, name)
    Column(
        modifier.tap({ vm.onPrayerTap(slot) }, enabled = available, haptic = true, finishes = onTime == null).heightIn(min = 48.dp)
            .semantics { stateDescription = state }.testTag("prayer_${slot.name}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CheckCircle(
            onTime != null, if (onTime == false) PrayerPale else OnHero, Area.PRAYER.fill,
            if (available) OnHero else OnHero.copy(alpha = 0.4f), Modifier.testTag("prayer_check_${slot.name}"),
        )
        Text(name, style = MaterialTheme.typography.labelMedium, color = if (available) OnHero else PrayerPale, textAlign = TextAlign.Center)
    }
}
