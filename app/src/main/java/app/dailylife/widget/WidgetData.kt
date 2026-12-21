package app.dailylife.widget

import app.dailylife.AppContainer
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.stats.PrayerMark
import app.dailylife.grow.CHALLENGE_MINUTES
import app.dailylife.grow.resolveChallenge
import app.dailylife.today.Clock24
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** Everything the widget shows, read from the same places as the Today tab. [next] is null until a city is chosen. */
data class WidgetData(
    val lang: Lang, val date: LocalDate, val city: String, val next: Next?, val prayers: List<Prayer>, val challenge: Challenge,
) {
    data class Next(val slot: PrayerSlot, val time: String, val at: Instant, private val clock: Clock) {
        fun remainingMillis(): Long = Duration.between(clock.instant(), at).toMillis().coerceAtLeast(0)
    }

    /** [canTick]: a tick here is certain. Not begun yet, or its time has passed and the app must ask: the tap opens Today. */
    data class Prayer(val slot: PrayerSlot, val time: String, val done: Boolean, val isNext: Boolean, val canTick: Boolean)

    data class Challenge(val text: String, val done: Boolean, val endsAt: Instant?, private val clock: Clock) {
        fun remainingMillis(): Long? = endsAt?.let { Duration.between(clock.instant(), it).toMillis().coerceAtLeast(0) }
    }
}

private const val CHALLENGE_DAYS = 30L

internal suspend fun loadWidgetData(container: AppContainer): WidgetData {
    val s = container.settings.settings.first()
    val zone = s.place?.zone ?: container.clock.zone
    val now = ZonedDateTime.now(container.clock.withZone(zone))
    val date = now.toLocalDate()
    val logs = container.logs.logs(date.minusDays(CHALLENGE_DAYS), date).first()
    val session = container.challengeSession
    val challenge = resolveChallenge(date, logs.challenges, session.skip(date))
    val endsAt = session.startedAt(date)?.plus(Duration.ofMinutes(CHALLENGE_MINUTES))
    val shown = WidgetData.Challenge(challenge.text(s.lang), challenge.done, endsAt, container.clock)
    val place = s.place ?: return WidgetData(s.lang, date, "", null, emptyList(), shown)

    val today = PrayerSchedule.day(date, place.coordinates, zone, s.nudges, s.highLat)
    val tomorrow = PrayerSchedule.day(date.plusDays(1), place.coordinates, zone, s.nudges, s.highLat)
    val next = PrayerSchedule.next(now, today, tomorrow)
    val done = logs.prayers.filter { it.date == date }.map { it.slot }.toSet()
    return WidgetData(
        lang = s.lang, date = date, city = place.nameIn(s.lang),
        next = WidgetData.Next(next.slot, next.at.format(Clock24), next.at.toInstant(), container.clock),
        prayers = today.slots.map {
            WidgetData.Prayer(
                it.slot, it.start.format(Clock24), it.slot in done,
                // After the last one the next prayer is tomorrow's: nothing in today's row is "next".
                isNext = it.slot == next.slot && it.start == next.at,
                canTick = it.slot in done || PrayerSchedule.isWithinSlot(it, now),
            )
        },
        challenge = shown,
    )
}

/** Ticks or unticks today's [slot]. A tick outside the prayer's time is left to the app, which asks "on time?". */
internal suspend fun togglePrayer(container: AppContainer, date: LocalDate, slot: PrayerSlot) {
    val data = loadWidgetData(container)
    val prayer = data.prayers.firstOrNull { it.slot == slot } ?: return
    // A widget left over from yesterday must not tick today, nor yesterday unseen.
    if (data.date != date || !prayer.canTick) return
    if (prayer.done) container.logs.unmarkPrayer(date, slot) else container.logs.markPrayer(PrayerMark(date, slot, onTime = true))
}
