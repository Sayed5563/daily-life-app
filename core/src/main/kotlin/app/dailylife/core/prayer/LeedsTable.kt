package app.dailylife.core.prayer

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One day of the office timetable for Leeds, as London clock time. [midnight] may fall on the next calendar day. */
data class LeedsTimes(
    val dawn: ZonedDateTime,
    val sunrise: ZonedDateTime,
    val noon: ZonedDateTime,
    val sunset: ZonedDateTime,
    val maghrib: ZonedDateTime,
    val midnight: ZonedDateTime,
)

/**
 * Sistani's office timetable for Leeds (najaf.org). The data in [LEEDS_TABLE_ROWS] is stored as GMT minutes, so
 * the clock change of whichever year is asked for is applied by converting GMT to Europe/London.
 */
object LeedsTable {
    private val LONDON: ZoneId = ZoneId.of("Europe/London")
    private val CENTRE = Coordinates(53.8008, -1.5491)
    private const val RADIUS_KM = 25.0

    private val rows: Map<Pair<Int, Int>, IntArray> = LEEDS_TABLE_ROWS.associate { line ->
        val (key, rest) = line.split(' ', limit = 2)
        val (m, d) = key.split('-').map { it.toInt() }
        (m to d) to rest.split(' ').map { it.toInt() }.toIntArray()
    }

    /**
     * True when the table is the right source: within 25 km of Leeds. The phone's stored zone does not matter
     * (a phone may report GMT, UTC or GB), because [times] always builds Europe/London instants.
     */
    fun applies(place: Coordinates): Boolean = distanceKm(place, CENTRE) <= RADIUS_KM

    fun times(date: LocalDate): LeedsTimes {
        // The table has no 29 February; it uses the 28 February row.
        val key = if (date.monthValue == 2 && date.dayOfMonth == 29) 2 to 28 else date.monthValue to date.dayOfMonth
        val r = rows.getValue(key)
        fun at(minutes: Int): ZonedDateTime =
            date.atStartOfDay().plusMinutes(minutes.toLong()).atZone(ZoneOffset.UTC).withZoneSameInstant(LONDON)
        return LeedsTimes(at(r[0]), at(r[1]), at(r[2]), at(r[3]), at(r[4]), at(r[5]))
    }

    private fun distanceKm(a: Coordinates, b: Coordinates): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLng / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(h))
    }
}
