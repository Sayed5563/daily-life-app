package app.dailylife.core.day

import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSlot
import java.time.Duration
import java.time.ZonedDateTime

/** The light of a time of day. */
enum class Light { NIGHT, DAWN, DAY, DUSK }

/** Between two lights: [at] is 0 at [from] and 1 at [to]. */
data class Sky(val from: Light, val to: Light, val at: Float)

/** The light at [now], following the real dawn, sunrise and sunset of [day]; by the clock alone when there is no city. */
fun skyAt(now: ZonedDateTime, day: PrayerDay?): Sky {
    val midnight = now.toLocalDate().atStartOfDay(now.zone)
    fun minute(t: ZonedDateTime) = Duration.between(midnight, t).toMinutes()
    val dawn = day?.let { minute(it[PrayerSlot.FAJR].start) } ?: (6 * 60L)
    val sunrise = day?.let { minute(it[PrayerSlot.FAJR].end) } ?: (7 * 60L + 30)
    val sunset = day?.let { minute(it[PrayerSlot.DHUHR_ASR].end) } ?: (18 * 60L + 30)
    val points = mutableListOf(0L to Light.NIGHT)
    listOf(
        dawn to Light.NIGHT, dawn + 30 to Light.DAWN, sunrise to Light.DAWN, sunrise + 60 to Light.DAY,
        sunset - 75 to Light.DAY, sunset - 30 to Light.DUSK, sunset + 20 to Light.DUSK, sunset + 75 to Light.NIGHT,
        // Far north the times come close together: the order still holds.
    ).forEach { (t, light) -> points += maxOf(t, points.last().first) to light }
    val at = minute(now)
    val i = points.indexOfLast { it.first <= at }
    val (start, from) = points[i]
    val (end, to) = points.getOrNull(i + 1) ?: return Sky(from, from, 0f)
    return if (from == to || end == start) Sky(from, from, 0f) else Sky(from, to, (at - start).toFloat() / (end - start))
}
