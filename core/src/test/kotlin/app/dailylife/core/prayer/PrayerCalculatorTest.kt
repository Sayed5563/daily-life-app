package app.dailylife.core.prayer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

class PrayerCalculatorTest {
    private val leeds = Coordinates(53.8008, -1.5491)
    private val london = ZoneId.of("Europe/London")

    private fun near(expected: String, actual: ZonedDateTime) {
        val d = abs(Duration.between(LocalTime.parse(expected), actual.toLocalTime()).toMinutes())
        assertTrue(d <= 1, "expected $expected, got ${actual.toLocalTime()}")
    }

    @ParameterizedTest
    @CsvSource(
        // date,      fajr,  sunrise, dhuhr, sunset, maghrib, isha, midnight
        "2027-03-20, 04:24, 06:09, 12:14, 18:19, 18:41, 19:50, 23:22",
        "2027-06-21, 02:45, 04:35, 13:08, 21:41, 22:09, 23:18, 00:13",
        "2027-12-21, 06:23, 08:22, 12:04, 15:47, 16:14, 17:31, 23:05",
        "2027-10-30, 06:16, 08:02, 12:50, 17:37, 18:00, 19:09, 23:57",
        "2027-03-28, 05:02, 06:50, 13:11, 19:34, 19:56, 21:07, 00:18", // clocks went forward that morning
        "2027-10-31, 05:18, 07:04, 11:50, 16:35, 16:58, 18:07, 22:56", // clocks went back that morning
    )
    fun leedsJafariAngleBased(
        date: String, fajr: String, sunrise: String, dhuhr: String,
        sunset: String, maghrib: String, isha: String, midnight: String,
    ) {
        val t = PrayerCalculator.times(LocalDate.parse(date), leeds, london)
        near(fajr, t.fajr)
        near(sunrise, t.sunrise)
        near(dhuhr, t.dhuhr)
        near(sunset, t.sunset)
        near(maghrib, t.maghrib)
        near(isha, t.isha)
        near(midnight, t.midnight)
    }

    @Test
    fun juneMidnightIsNextDay() {
        val t = PrayerCalculator.times(LocalDate.of(2027, 6, 21), leeds, london)
        assertEquals(LocalDate.of(2027, 6, 22), t.midnight.toLocalDate())
    }

    @Test
    fun oneSeventhRuleInJune() {
        val t = PrayerCalculator.times(LocalDate.of(2027, 6, 21), leeds, london, HighLatRule.ONE_SEVENTH)
        near("03:36", t.fajr)
        near("22:13", t.maghrib)
        near("22:40", t.isha)
    }
}
