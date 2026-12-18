package app.dailylife.core.prayer

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

data class Coordinates(val latitude: Double, val longitude: Double)

enum class HighLatRule { ANGLE_BASED, ONE_SEVENTH, NIGHT_MIDDLE }

data class SolarTimes(
    val fajr: ZonedDateTime,
    val sunrise: ZonedDateTime,
    val dhuhr: ZonedDateTime,
    val sunset: ZonedDateTime,
    val maghrib: ZonedDateTime,
    val isha: ZonedDateTime,
    val midnight: ZonedDateTime, // may fall on date + 1
)

/**
 * Ja'fari prayer times, ported from the praytimes.org v2.3 algorithm
 * (Fajr 16°, Maghrib 4°, Isha 14°, midnight halfway from sunset to Fajr).
 */
object PrayerCalculator {
    private const val FAJR_ANGLE = 16.0
    private const val MAGHRIB_ANGLE = 4.0
    private const val ISHA_ANGLE = 14.0
    private const val RISE_SET_ANGLE = 0.833

    fun times(
        date: LocalDate,
        place: Coordinates,
        zone: ZoneId,
        rule: HighLatRule = HighLatRule.ANGLE_BASED,
    ): SolarTimes {
        val lat = place.latitude
        val lng = place.longitude
        val jDate = julian(date) - lng / (15 * 24.0)

        fun sunPos(t: Double) = sunPosition(jDate + t / 24.0)
        fun midDay(t: Double) = fixHour(12 - sunPos(t).eqt)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sunPos(t).decl
            val noon = midDay(t)
            val h = dAcos((-dSin(angle) - dSin(decl) * dSin(lat)) / (dCos(decl) * dCos(lat))) / 15.0
            return if (ccw) noon - h else noon + h
        }

        // One refinement pass from the reference's initial guesses (in hours).
        var fajr = angleTime(FAJR_ANGLE, 5.0, ccw = true)
        val sunrise = angleTime(RISE_SET_ANGLE, 6.0, ccw = true)
        var dhuhr = midDay(12.0)
        val sunset = angleTime(RISE_SET_ANGLE, 18.0, ccw = false)
        var maghrib = angleTime(MAGHRIB_ANGLE, 18.0, ccw = false)
        var isha = angleTime(ISHA_ANGLE, 18.0, ccw = false)

        // Shift from solar to clock hours using the zone's offset on this date.
        val offsetHours = zone.rules.getOffset(date.atTime(LocalTime.NOON)).totalSeconds / 3600.0
        val tzAdjust = offsetHours - lng / 15.0
        fajr += tzAdjust
        val sunriseL = sunrise + tzAdjust
        dhuhr += tzAdjust
        val sunsetL = sunset + tzAdjust
        maghrib += tzAdjust
        isha += tzAdjust

        // High-latitude adjustment.
        val night = timeDiff(sunsetL, sunriseL)
        fun portion(angle: Double): Double = night * when (rule) {
            HighLatRule.ANGLE_BASED -> angle / 60.0
            HighLatRule.ONE_SEVENTH -> 1 / 7.0
            HighLatRule.NIGHT_MIDDLE -> 1 / 2.0
        }
        fun adjust(time: Double, base: Double, angle: Double, ccw: Boolean): Double {
            val p = portion(angle)
            val diff = if (ccw) timeDiff(time, base) else timeDiff(base, time)
            return if (time.isNaN() || diff > p) (if (ccw) base - p else base + p) else time
        }
        fajr = adjust(fajr, sunriseL, FAJR_ANGLE, ccw = true)
        isha = adjust(isha, sunsetL, ISHA_ANGLE, ccw = false)
        maghrib = adjust(maghrib, sunsetL, MAGHRIB_ANGLE, ccw = false)

        val midnight = sunsetL + timeDiff(sunsetL, fajr) / 2

        fun at(hours: Double): ZonedDateTime {
            require(hours.isFinite()) { "No prayer time for $date at $place" }
            val minutes = floor(hours * 60 + 0.5).toLong()
            return date.atStartOfDay().plusMinutes(minutes).atZone(zone)
        }
        return SolarTimes(
            fajr = at(fajr),
            sunrise = at(sunriseL),
            dhuhr = at(dhuhr),
            sunset = at(sunsetL),
            maghrib = at(maghrib),
            isha = at(isha),
            midnight = at(midnight),
        )
    }

    private class SunPosition(val decl: Double, val eqt: Double)

    // Ref: http://aa.usno.navy.mil/faq/docs/SunApprox.php
    private fun sunPosition(jd: Double): SunPosition {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = dAtan2(dCos(e) * dSin(l), dCos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = dAsin(dSin(e) * dSin(l))
        return SunPosition(decl, eqt)
    }

    // Julian day at 0h UT. Ref: Astronomical Algorithms by Jean Meeus.
    private fun julian(date: LocalDate): Double {
        var year = date.year
        var month = date.monthValue
        if (month <= 2) {
            year -= 1
            month += 12
        }
        val a = floor(year / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (year + 4716)) + floor(30.6001 * (month + 1)) + date.dayOfMonth + b - 1524.5
    }

    private fun timeDiff(t1: Double, t2: Double) = fixHour(t2 - t1)

    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(h: Double) = fix(h, 24.0)
    private fun fix(a: Double, mode: Double): Double {
        if (a.isNaN()) return a
        val r = a - mode * floor(a / mode)
        return if (r < 0) r + mode else r
    }

    private fun dSin(d: Double) = sin(Math.toRadians(d))
    private fun dCos(d: Double) = cos(Math.toRadians(d))
    private fun dAsin(x: Double) = Math.toDegrees(asin(x))
    private fun dAcos(x: Double) = Math.toDegrees(acos(x))
    private fun dAtan2(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
}
