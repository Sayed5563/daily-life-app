package app.dailylife.run

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.dailylife.AppContainer
import app.dailylife.R
import app.dailylife.core.day.Clash
import app.dailylife.core.day.RunDay
import app.dailylife.core.day.aboutMinutes
import app.dailylife.core.meals.MealBook
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.PrayerMark
import app.dailylife.today.slotName
import app.dailylife.ui.components.Notice
import app.dailylife.ui.nav.FeatherClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private val Clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** Today's run beside the rest of the day. [start]: when it is meant for, or this moment when no time is set or it has passed. */
data class RunFit(val start: ZonedDateTime, val planned: Boolean, val clash: Clash?, val free: LocalTime?, val lang: Lang)

/** What a run has to fit around. */
class RunAround(val settings: AppSettings, val marks: List<PrayerMark>, val meals: MealBook) {
    /** Null when the next run is not for today, has no steps, or there is no city to know the prayers of. */
    fun fit(ui: RunUi, at: Instant): RunFit? {
        val place = settings.place ?: return null
        val session = ui.next?.takeIf { it.runs } ?: return null
        val now = at.atZone(place.zone)
        val today = now.toLocalDate()
        if (ui.nextDate != today || ui.today != today) return null
        val planned = ui.state.choices.usual?.let { today.atTime(it).atZone(place.zone) }?.takeIf { it.isAfter(now) }
        val start = planned ?: now
        val day = RunDay(
            PrayerSchedule.day(today, place.coordinates, place.zone, settings.nudges, settings.highLat),
            marks.filter { it.date == today }.map { it.slot }.toSet(),
            if (settings.shows(Feature.MEALS)) meals.planFor(today)?.plan?.meals.orEmpty() else emptyList(),
        )
        val minutes = session.aboutMinutes
        val clash = day.clashes(start, minutes).firstOrNull()
        return RunFit(start, planned != null, clash, if (clash == null) null else day.freeStart(start, minutes), settings.lang)
    }
}

internal fun runAround(container: AppContainer): Flow<RunAround> {
    val today = LocalDate.now(container.clock)
    return combine(container.settings.settings, container.logs.logs(today.minusDays(1), today.plusYears(5)), container.meals.book) { s, l, m -> RunAround(s, l.prayers, m) }
}

/** What the run would get in the way of, and when nothing is in its way. */
@Composable
internal fun RunFitNotice(fit: RunFit) {
    val c = fit.clash ?: return
    val at = c.at.format(Clock)
    val what = when (c) {
        is Clash.PrayerEnds -> stringResource(R.string.fit_ends, slotName(c.slot), at)
        is Clash.PrayerStarts -> stringResource(R.string.fit_starts, slotName(c.slot), at)
        is Clash.MealDuring -> stringResource(R.string.fit_meal, c.meal.name.of(fit.lang), at)
        is Clash.MealBefore -> stringResource(R.string.fit_after_meal, c.meal.name.of(fit.lang), at)
    }
    val start = if (fit.planned) stringResource(R.string.fit_at, fit.start.format(Clock)) else stringResource(R.string.fit_now)
    val free = fit.free?.let { stringResource(R.string.fit_free, it.format(Clock)) }
    Notice(FeatherClock, listOfNotNull("$start $what", free).joinToString("\n"), "run_clash", Modifier)
}

/** For the line on Today: the time that is set, and that something is in its way. */
@Composable
internal fun fitLine(fit: RunFit): String = listOfNotNull(
    stringResource(R.string.start_next, fit.start.format(Clock)), if (fit.clash != null) stringResource(R.string.fit_short) else null,
).joinToString(" · ")
