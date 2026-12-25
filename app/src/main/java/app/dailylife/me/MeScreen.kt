package app.dailylife.me

import app.dailylife.ui.motion.growsInto
import app.dailylife.ui.motion.ScreenSkeleton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.nav.FeatherCalendarCheck
import app.dailylife.ui.components.OpenRow
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.settings.Feature
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherAlarm
import app.dailylife.ui.nav.FeatherEye
import app.dailylife.ui.nav.shows
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.ProgressRing
import app.dailylife.ui.components.StatTile
import app.dailylife.ui.motion.rememberCount
import app.dailylife.ui.motion.LoadingGate
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherClock
import app.dailylife.wake.WakeAlarms
import app.dailylife.wake.WakeTime
import app.dailylife.wake.rememberWakeProblems
import java.time.ZoneId
import app.dailylife.ui.nav.FeatherGlobe
import app.dailylife.ui.nav.FeatherLifeBuoy
import app.dailylife.ui.nav.FeatherSmartphone
import app.dailylife.ui.nav.FeatherSun
import app.dailylife.me.settings.text
import app.dailylife.save.rememberLook
import app.dailylife.ui.nav.FeatherMapPin
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.OnHeroSoft
import app.dailylife.ui.theme.PrayerPale
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.heroNumber
import app.dailylife.ui.theme.screenTitle
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Whole minutes as "4h 10m", "5h" or "10m". */
@Composable
internal fun duration(minutes: Int): String = when {
    minutes % 60 == 0 && minutes > 0 -> stringResource(R.string.dur_h, minutes / 60)
    minutes < 60 -> stringResource(R.string.dur_m, minutes)
    else -> stringResource(R.string.dur_hm, minutes / 60, minutes % 60)
}

@Composable
internal fun templateName(t: DayTemplate): String = stringResource(
    when (t) {
        DayTemplate.STUDENT -> R.string.day_student
        DayTemplate.WORKER -> R.string.day_worker
        DayTemplate.WEEKEND -> R.string.day_weekend
        DayTemplate.EMPTY -> R.string.me_template_empty
    },
)

/** Me tab: this week at a glance (prayers hero, gaming and reading tiles), the habit month grid, then the settings list. */
@Composable
fun MeScreen(vm: MeViewModel, wake: WakeAlarms, onOpen: (String) -> Unit) {
    val state by vm.ui.collectAsState()
    LoadingGate(state != null, placeholder = { ScreenSkeleton(Modifier.statusBarsPadding(), listOf(132.dp, 132.dp, 360.dp)) }) {
    val u = state ?: return@LoadingGate
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("me_screen"),
        verticalArrangement = Arrangement.spacedBy(Spacing.Section),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.tab_me), style = MaterialTheme.typography.screenTitle, color = Ink)
                    Text(
                        stringResource(R.string.me_week_range, u.weekStart.format(dayMonth), u.weekEnd.format(dayMonth)),
                        style = MaterialTheme.typography.bodyLarge, color = InkSecondary,
                    )
                }
                val best = ShownHabits.maxOf { u.streaks[it] ?: 0 }
                if (best > 0) StreakChip(best)
            }
            Box(Modifier.appearIn(0)) { WeekCards(u) { onOpen(Routes.WEEK) } }
            if (u.week.lockOffCount > 0) {
                Text(
                    pluralStringResource(R.plurals.me_lock_off, u.week.lockOffCount, u.week.lockOffCount),
                    style = MaterialTheme.typography.bodyMedium, color = Area.GAMING.strong,
                    modifier = Modifier.padding(horizontal = 24.dp).testTag("me_lock_off"),
                )
            }
        }
        if (shows(Feature.MONTH)) Box(Modifier.appearIn(1).padding(horizontal = Spacing.Screen)) { HeatMap(u, vm) }
        Box(Modifier.appearIn(2)) { SettingsList(u, wake, onOpen) }
    }
    }
}

/** The best current streak across the habits, as an orange flame chip. */
@Composable
private fun StreakChip(days: Int) {
    Row(
        Modifier.clip(RoundedCornerShape(percent = 50)).background(Area.GAMING.tint).padding(horizontal = 12.dp, vertical = 8.dp).testTag("me_streak_chip"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("\uD83D\uDD25", style = MaterialTheme.typography.labelLarge)
        Text(
            pluralStringResource(R.plurals.me_streak, days, days),
            style = MaterialTheme.typography.labelLarge, color = Area.GAMING.strong,
        )
    }
}

@Composable
private fun WeekCards(u: MeUi, onWeek: () -> Unit) {
    val w = u.week
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrayersHero(u)
        AppCard(Modifier.growsInto(Routes.WEEK).fillMaxWidth(), RowShapeA) {
            OpenRow(FeatherCalendarCheck, Area.PRAYER, stringResource(R.string.wk_title), "", "row_week", last = true, sub = stringResource(R.string.wk_row), onClick = onWeek)
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                FeatherMonitor, Area.GAMING, stringResource(R.string.me_gaming), duration(rememberCount(w.limitUsedMinutes)),
                progress = null,
                modifier = Modifier.weight(1f).fillMaxHeight(), tag = "week_time",
                extra = stringResource(R.string.me_gaming_a_day, duration(u.settings.gamingMinutes)),
            )
            StatTile(
                FeatherBookOpen, Area.READING, stringResource(R.string.me_pages), rememberCount(w.pages).toString(),
                progress = null, modifier = Modifier.weight(1f).fillMaxHeight(), tag = "week_pages",
            )
        }
    }
}

@Composable
private fun PrayersHero(u: MeUi) {
    val w = u.week
    HeroCard(Area.PRAYER, Modifier.fillMaxWidth().testTag("week_prayers")) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.me_hero_title), style = MaterialTheme.typography.labelLarge, color = PrayerPale)
                Text(
                    stringResource(R.string.tile_prayers_value, rememberCount(w.prayersOnTime), w.prayersTotal),
                    style = MaterialTheme.typography.heroNumber, color = OnHero,
                )
                val last = u.prayersOnTimeLastWeek
                if (last != null) {
                    val diff = w.prayersOnTime - last
                    Text(
                        when {
                            diff > 0 -> stringResource(R.string.me_vs_more, diff)
                            diff < 0 -> stringResource(R.string.me_vs_fewer, -diff)
                            else -> stringResource(R.string.me_vs_same)
                        },
                        style = MaterialTheme.typography.bodyMedium, color = PrayerPale, modifier = Modifier.testTag("week_vs_last"),
                    )
                }
            }
            ProgressRing(
                if (w.prayersTotal > 0) w.prayersOnTime.toFloat() / w.prayersTotal else 0f, Area.PRAYER, 88.dp, 9.dp,
                track = OnHeroSoft, arc = OnHero,
            ) {
                Icon(FeatherMoon, null, tint = OnHero, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun SettingsList(u: MeUi, wake: WakeAlarms, onOpen: (String) -> Unit) {
    val s = u.settings
    val lockTime = s.lock.bedtime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
    Column(Modifier.fillMaxWidth().padding(start = Spacing.Screen, end = Spacing.Screen, bottom = Spacing.Section), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.me_settings), style = MaterialTheme.typography.cardTitle, color = Ink,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        AppCard(Modifier.fillMaxWidth()) {
            val alarms by wake.alarms.collectAsState()
            val rules by wake.settings.rules.collectAsState()
            val next = remember(alarms, rules) { wake.next()?.second }
            SettingsRow(
                FeatherAlarm, Area.PRAYER, R.string.me_row_wake,
                when {
                    next == null -> stringResource(R.string.me_off)
                    rememberWakeProblems().isNotEmpty() -> stringResource(R.string.wake_check)
                    else -> next.atZone(ZoneId.systemDefault()).toLocalTime().format(WakeTime)
                },
                "row_wake", to = Routes.WAKE_SETTINGS, onOpen = onOpen
            )
            SettingsRow(FeatherMapPin, Area.PRAYER, R.string.me_row_prayer, s.place?.nameIn(s.lang) ?: stringResource(R.string.me_no_city), "row_prayer", to = Routes.SETTINGS_PRAYER, onOpen = onOpen)
            if (shows(Feature.GAMING)) SettingsRow(FeatherMonitor, Area.GAMING, R.string.tile_gaming, duration(s.gamingMinutes), "row_gaming", to = Routes.SETTINGS_GAMING, onOpen = onOpen)
            if (shows(Feature.NIGHT_LOCK)) SettingsRow(
                FeatherMoon, Area.SLATE, R.string.me_row_lock,
                if (s.lock.enabled) pluralStringResource(R.plurals.me_lock_summary, s.lock.lockedPackages.size, lockTime, s.lock.lockedPackages.size)
                else stringResource(R.string.me_off),
                "row_lock", to = Routes.SETTINGS_LOCK, onOpen = onOpen
            )
            SettingsRow(
                FeatherGlobe, Area.CYAN, R.string.me_row_language,
                stringResource(if (s.lang == Lang.AR) R.string.language_arabic else R.string.language_english), "row_language", to = Routes.SETTINGS_LANGUAGE, onOpen = onOpen
            )
            SettingsRow(FeatherSun, Area.READING, R.string.look_title, stringResource(rememberLook().text), "row_look", to = Routes.SETTINGS_LOOK, onOpen = onOpen)
            SettingsRow(FeatherEye, Area.PRAYER, R.string.feat_title, "", "row_features", to = Routes.SETTINGS_FEATURES, onOpen = onOpen)
            SettingsRow(FeatherSmartphone, Area.GROW, R.string.save_title, "", "row_save", to = Routes.SETTINGS_SAVE, onOpen = onOpen)
            SettingsRow(FeatherLifeBuoy, Area.AMBER, R.string.me_row_help, "", "row_help", last = true, to = Routes.SETTINGS_HELP, onOpen = onOpen)
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, area: Area, label: Int, value: String, tag: String, last: Boolean = false, to: String, onOpen: (String) -> Unit) {
    Column(Modifier.growsInto(to).tap({ onOpen(to) }).fillMaxWidth().testTag(tag)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconCircle(icon, area, size = 36.dp)
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.weight(1f))
            if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            Icon(FeatherChevronRight, contentDescription = null, tint = InkMuted, modifier = Modifier.size(18.dp))
        }
        if (!last) Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(Canvas))
    }
}
