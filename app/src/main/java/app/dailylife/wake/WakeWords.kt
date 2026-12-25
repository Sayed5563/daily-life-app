package app.dailylife.wake

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.dailylife.R
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeCategory
import app.dailylife.core.wake.WakeSkip
import app.dailylife.ui.nav.FeatherActivity
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherBriefcase
import app.dailylife.ui.nav.FeatherGraduationCap
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.nav.FeatherUser
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

/** 13:05, not 1:05 pm. Set by [WakeSettings], read by every time an alarm shows. */
internal var hour24 by mutableStateOf(true)

private val Clock24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val Clock12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val Clock12Ar = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("ar"))

/** How an alarm's time is written. */
internal val WakeTime: DateTimeFormatter get() = if (hour24) Clock24 else if (Locale.getDefault().language == "ar") Clock12Ar else Clock12

/** "8 h 50 min", rounded up: 7:00 seen at 6:58:30 is in 2 minutes. */
internal fun lengthText(r: Resources, length: Duration): String {
    val minutes = ((length.seconds.coerceAtLeast(0) + 59) / 60).toInt()
    val days = minutes / (24 * 60)
    return when {
        days > 0 -> r.getString(R.string.dur_dh, days, minutes / 60 % 24)
        minutes < 60 -> r.getString(R.string.dur_m, minutes)
        minutes % 60 == 0 -> r.getString(R.string.dur_h, minutes / 60)
        else -> r.getString(R.string.dur_hm, minutes / 60, minutes % 60)
    }
}

/** "Today 07:00", "Tomorrow 07:00", "Saturday 07:00". */
internal fun dayAndTime(r: Resources, at: Instant, now: Instant): String {
    val zone = ZoneId.systemDefault()
    val moment = at.atZone(zone)
    val today = now.atZone(zone).toLocalDate()
    return dayName(r, moment.toLocalDate(), today) + " " + moment.toLocalTime().format(WakeTime)
}

internal fun dayName(r: Resources, day: LocalDate, today: LocalDate): String = when (day) {
    today -> r.getString(R.string.wake_today)
    today.plusDays(1) -> r.getString(R.string.wake_tomorrow)
    today.minusDays(1) -> r.getString(R.string.wake_yesterday)
    else -> if (day > today && day < today.plusDays(7)) day.dayOfWeek.getDisplayName(TextStyle.FULL, r.configuration.locales[0])
    else day.format(DateTimeFormatter.ofPattern("EEE d MMM", r.configuration.locales[0]))
}

/** Why an alarm stays quiet, in the user's words. */
internal fun whyText(r: Resources, wake: WakeAlarms, why: WakeSkip): String = when (why) {
    WakeSkip.QUIET -> r.getString(R.string.wake_why_quiet)
    WakeSkip.PROFILE -> r.getString(R.string.wake_why_profile, wake.settings.rules.value.profile?.name.orEmpty())
}

/** "Won't ring Tomorrow 06:30: quiet hours. Next: Monday 07:30." */
internal fun skipText(r: Resources, wake: WakeAlarms, s: WakeAlarms.Skipped): String =
    r.getString(R.string.wake_skip, dayAndTime(r, s.at, wake.now()), whyText(r, wake, s.why)) + " " +
        (s.next?.let { r.getString(R.string.wake_skip_next, dayAndTime(r, it, wake.now())) } ?: r.getString(R.string.wake_skip_never))

/** The time now, every half minute: for "rings in". */
@Composable
internal fun rememberNow(wake: WakeAlarms, everyMs: Long = 15_000): Instant {
    val now by produceState(wake.now(), wake, everyMs) {
        while (true) {
            delay(everyMs)
            value = wake.now()
        }
    }
    return now
}

/** "Every day", "Mon, Fri", "Today", "Tomorrow", or "Snoozed until 07:05". */
@Composable
internal fun whenText(alarm: WakeAlarm, wake: WakeAlarms): String {
    val zone = ZoneId.systemDefault()
    val snoozed = alarm.snoozedUntil
    val locale = LocalConfiguration.current.locales[0]
    return when {
        alarm.on && snoozed != null -> stringResource(R.string.wake_snoozed, snoozed.atZone(zone).toLocalTime().format(WakeTime))
        alarm.days.size == 7 -> stringResource(R.string.wake_every_day)
        !alarm.once -> alarm.days.sorted().map { it.getDisplayName(TextStyle.SHORT, locale) }.joinToString(stringResource(R.string.list_separator))
        !alarm.on -> stringResource(R.string.wake_once)
        else -> {
            val today = wake.now().atZone(zone).toLocalDate()
            // The day it is set for, also when it will be skipped: the note under it says so.
            val day = (wake.skipped(alarm)?.at ?: wake.due(alarm))?.atZone(zone)?.toLocalDate()
            dayName(LocalContext.current.resources, day ?: today, today)
        }
    }
}

@Composable
internal fun categoryName(c: WakeCategory): String = stringResource(
    when (c) {
        WakeCategory.WORK -> R.string.wake_c_work
        WakeCategory.SCHOOL -> R.string.wake_c_school
        WakeCategory.GYM -> R.string.wake_c_gym
        WakeCategory.STUDY -> R.string.wake_c_study
        WakeCategory.PERSONAL -> R.string.wake_c_personal
        WakeCategory.OTHER -> R.string.wake_c_other
    },
)

internal fun WakeCategory.icon() = when (this) {
    WakeCategory.WORK -> FeatherBriefcase
    WakeCategory.SCHOOL -> FeatherGraduationCap
    WakeCategory.GYM -> FeatherActivity
    WakeCategory.STUDY -> FeatherBookOpen
    WakeCategory.PERSONAL -> FeatherUser
    WakeCategory.OTHER -> FeatherStar
}
