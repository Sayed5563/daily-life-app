package app.dailylife.core.prayer

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

enum class PrayerSlot { FAJR, DHUHR_ASR, MAGHRIB_ISHA }

data class SlotTime(val slot: PrayerSlot, val start: ZonedDateTime, val end: ZonedDateTime)

data class PrayerDay(
    val date: LocalDate,
    val slots: List<SlotTime>,
    val source: PrayerSource = PrayerSource.CALCULATED,
) {
    operator fun get(slot: PrayerSlot): SlotTime = slots.first { it.slot == slot }
}

data class NextPrayer(val slot: PrayerSlot, val at: ZonedDateTime, val remaining: Duration)

object PrayerSchedule {
    private const val MAX_NUDGE = 30

    fun day(
        date: LocalDate,
        place: Coordinates,
        zone: ZoneId,
        nudges: Map<PrayerSlot, Int> = emptyMap(),
        rule: HighLatRule = HighLatRule.ANGLE_BASED,
    ): PrayerDay {
        fun nudged(slot: PrayerSlot, start: ZonedDateTime) =
            start.plusMinutes(clampNudge(nudges[slot] ?: 0).toLong())
        // Leeds follows Sistani's office timetable, always in Europe/London; everywhere else is calculated.
        if (LeedsTable.applies(place)) {
            val t = LeedsTable.times(date)
            return PrayerDay(
                date,
                listOf(
                    SlotTime(PrayerSlot.FAJR, nudged(PrayerSlot.FAJR, t.dawn), t.sunrise),
                    SlotTime(PrayerSlot.DHUHR_ASR, nudged(PrayerSlot.DHUHR_ASR, t.noon), t.sunset),
                    SlotTime(PrayerSlot.MAGHRIB_ISHA, nudged(PrayerSlot.MAGHRIB_ISHA, t.maghrib), t.midnight),
                ),
                PrayerSource.LEEDS_SISTANI_OFFICE,
            )
        }
        val t = calculated(date, place, zone, rule)
        return PrayerDay(
            date,
            listOf(
                SlotTime(PrayerSlot.FAJR, nudged(PrayerSlot.FAJR, t.fajr), t.sunrise),
                SlotTime(PrayerSlot.DHUHR_ASR, nudged(PrayerSlot.DHUHR_ASR, t.dhuhr), t.sunset),
                SlotTime(PrayerSlot.MAGHRIB_ISHA, nudged(PrayerSlot.MAGHRIB_ISHA, t.maghrib), t.midnight),
            ),
        )
    }

    private data class TimesKey(val date: LocalDate, val place: Coordinates, val zone: ZoneId, val rule: HighLatRule)

    /** The last few days worked out: every screen, alarm and widget asks for the same two or three. */
    private val recent = object : LinkedHashMap<TimesKey, SolarTimes>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TimesKey, SolarTimes>?) = size > 12
    }

    private fun calculated(date: LocalDate, place: Coordinates, zone: ZoneId, rule: HighLatRule): SolarTimes = synchronized(recent) {
        recent.getOrPut(TimesKey(date, place, zone, rule)) { PrayerCalculator.times(date, place, zone, rule) }
    }

    fun next(now: ZonedDateTime, today: PrayerDay, tomorrow: PrayerDay): NextPrayer {
        val slot = (today.slots + tomorrow.slots).first { it.start.isAfter(now) }
        return NextPrayer(slot.slot, slot.start, Duration.between(now, slot.start))
    }

    fun isWithinSlot(slot: SlotTime, at: ZonedDateTime): Boolean =
        !at.isBefore(slot.start) && !at.isAfter(slot.end)

    fun clampNudge(minutes: Int): Int = minutes.coerceIn(-MAX_NUDGE, MAX_NUDGE)

    /** When the wait for the next prayer began: the last start before [now]. Before Fajr that is about yesterday's last one. */
    fun lastStart(now: ZonedDateTime, today: PrayerDay): ZonedDateTime =
        today.slots.map { it.start }.lastOrNull { !it.isAfter(now) } ?: today.slots.last().start.minusDays(1)
}
