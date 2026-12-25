package app.dailylife.widget

import app.dailylife.ui.theme.Paint
import app.dailylife.AppContainer
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.today.Clock24
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** Everything the widget shows: only prayer times. [next] is null until a city is chosen. */
data class WidgetData(val lang: Lang, val city: String, val next: Next?, val prayers: List<Prayer>, val paint: Paint = Paint.ORANGE) {
    /**
     * [from]: when the wait for it began, where the bar is empty. [now]: when this was read; it also makes every reading a
     * new value, or a widget still being drawn would take "only the time moved on" for "nothing changed".
     */
    data class Next(val slot: PrayerSlot, val time: String, val from: Instant, val at: Instant, val now: Instant, private val clock: Clock) {
        /** For the ticking clock, exact at the moment it is drawn. */
        fun remainingMillis(): Long = Duration.between(clock.instant(), at).toMillis().coerceAtLeast(0)

        /** How much of the wait is over, 0 to 1. */
        fun progress(): Float = (Duration.between(from, now).toMillis().toFloat() / Duration.between(from, at).toMillis().coerceAtLeast(1)).coerceIn(0f, 1f)

        /** The last minutes: the widget changes colour. */
        fun soon(): Boolean = !now.isBefore(at.minus(SOON))

        /** When the widget should be drawn again: a small step of the bar, or the change of colour if that is sooner. */
        fun redrawAt(): Instant {
            val step = now.plus(STEP)
            val soon = at.minus(SOON)
            return if (soon.isAfter(now) && soon.isBefore(step)) soon else step
        }
    }

    data class Prayer(val slot: PrayerSlot, val time: String, val isNext: Boolean)

    companion object {
        val SOON: Duration = Duration.ofMinutes(15)
        val STEP: Duration = Duration.ofMinutes(5)
    }
}

internal suspend fun loadWidgetData(container: AppContainer, paint: Paint = Paint.ORANGE): WidgetData {
    val s = container.settings.settings.first()
    val place = s.place ?: return WidgetData(s.lang, "", null, emptyList(), paint)
    val now = ZonedDateTime.now(container.clock.withZone(place.zone))
    val date = now.toLocalDate()
    val today = PrayerSchedule.day(date, place.coordinates, place.zone, s.nudges, s.highLat)
    val tomorrow = PrayerSchedule.day(date.plusDays(1), place.coordinates, place.zone, s.nudges, s.highLat)
    val next = PrayerSchedule.next(now, today, tomorrow)
    return WidgetData(
        lang = s.lang, city = place.nameIn(s.lang),
        next = WidgetData.Next(next.slot, next.at.format(Clock24), PrayerSchedule.lastStart(now, today).toInstant(), next.at.toInstant(), now.toInstant(), container.clock),
        // After the last one the next prayer is tomorrow's: nothing in today's row is "next".
        prayers = today.slots.map { WidgetData.Prayer(it.slot, it.start.format(Clock24), isNext = it.slot == next.slot && it.start == next.at) }, paint = paint,
    )
}
