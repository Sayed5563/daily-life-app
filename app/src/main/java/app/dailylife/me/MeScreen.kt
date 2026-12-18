package app.dailylife.me

import app.dailylife.ui.motion.LoadingGate
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.AnimatedCount
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.settings.Lang
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherCalendarCheck
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherGlobe
import app.dailylife.ui.nav.FeatherHourglass
import app.dailylife.ui.nav.FeatherLifeBuoy
import app.dailylife.ui.nav.FeatherMapPin
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.Routes
import app.dailylife.ui.theme.CardShadow
import app.dailylife.ui.theme.HeroShadow
import app.dailylife.ui.theme.RowShape
import app.dailylife.ui.theme.SlateShadow
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.softShadow
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.DuskText
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Sand
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.SlateMuted
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary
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

/** Me tab (Subframe page 5): this week at a glance, the heat map, then the settings list. */
@Composable
fun MeScreen(vm: MeViewModel, onOpen: (String) -> Unit) {
    val state by vm.ui.collectAsState()
    LoadingGate(state != null) {
    val u = state ?: return@LoadingGate
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", locale)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).testTag("me_screen"),
        verticalArrangement = Arrangement.spacedBy(Spacing.Section),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.tab_me), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(
                stringResource(R.string.me_week_range, u.weekStart.format(dayMonth), u.weekEnd.format(dayMonth)),
                style = MaterialTheme.typography.bodyLarge, color = TextSecondary,
            )
        }
        Box(Modifier.appearIn(0)) { WeekCards(u) }
        if (u.week.lockOffCount > 0) {
            Text(
                pluralStringResource(R.plurals.me_lock_off, u.week.lockOffCount, u.week.lockOffCount),
                style = MaterialTheme.typography.bodyMedium, color = DuskText,
                modifier = Modifier.padding(horizontal = 24.dp).testTag("me_lock_off"),
            )
        }
        }
        Box(Modifier.appearIn(1).padding(horizontal = Spacing.Screen)) { HeatMap(u, vm) }
        Box(Modifier.appearIn(2)) { SettingsList(u, onOpen) }
    }
    }
}

@Composable
private fun WeekCards(u: MeUi) {
    val w = u.week
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.Screen), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard(Modifier.weight(1f), FeatherMoon, Sand, dark = true, "week_prayers", stringResource(R.string.me_prayers_on_time)) {
            AnimatedCount(w.prayersOnTime) { on -> Text("$on/${w.prayersTotal}", style = StatStyle, color = Surface) }
        }
        StatCard(Modifier.weight(1.3f), FeatherHourglass, DuskText, dark = false, "week_time", stringResource(R.string.me_gaming)) {
            val planned = stringResource(R.string.me_of_planned, duration(w.limitPlannedMinutes))
            AnimatedCount(w.limitUsedMinutes) { minutes ->
                val used = duration(minutes)
                Text(
                    buildAnnotatedString {
                        append(used)
                        withStyle(SpanStyle(fontSize = 13.sp, color = TextSecondary)) { append(" $planned") }
                    },
                    style = StatStyle, color = TextPrimary,
                )
            }
        }
        StatCard(Modifier.weight(1f), FeatherBookOpen, Dusk, dark = false, "week_pages", stringResource(R.string.me_pages)) {
            AnimatedCount(w.pages) { pages -> Text(pages.toString(), style = StatStyle, color = TextPrimary) }
        }
    }
}

private val StatStyle
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 28.sp)

@Composable
private fun StatCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    dark: Boolean,
    tag: String,
    caption: String,
    value: @Composable () -> Unit,
) {
    Column(
        modifier.then(if (dark) Modifier.softShadow(SlateShadow, RowShape).clip(RowShape).background(Slate) else Modifier.floatingCard(RowShape, CardShadow))
            .padding(16.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        value()
        Text(caption, style = MaterialTheme.typography.labelSmall, color = if (dark) SlateMuted else TextSecondary)
    }
}

@Composable
private fun SettingsList(u: MeUi, onOpen: (String) -> Unit) {
    val s = u.settings
    val todayTemplate = s.week[u.today.dayOfWeek]
    val lockTime = s.lock.bedtime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
    Column(Modifier.fillMaxWidth().padding(start = Spacing.Screen, end = Spacing.Screen, bottom = Spacing.Section), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.me_settings), style = MaterialTheme.typography.labelLarge, color = TextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Column(Modifier.fillMaxWidth().floatingCard(RowShape, CardShadow)) {
            SettingsRow(FeatherMapPin, R.string.me_row_prayer, s.place?.name ?: stringResource(R.string.me_no_city), "row_prayer") { onOpen(Routes.SETTINGS_PRAYER) }
            SettingsRow(FeatherCalendarCheck, R.string.me_row_days, todayTemplate?.let { templateName(it) }.orEmpty(), "row_days") { onOpen(Routes.SETTINGS_DAYS) }
            SettingsRow(
                FeatherMoon, R.string.me_row_lock,
                if (s.lock.enabled) pluralStringResource(R.plurals.me_lock_summary, s.lock.lockedPackages.size, lockTime, s.lock.lockedPackages.size)
                else stringResource(R.string.me_off),
                "row_lock",
            ) { onOpen(Routes.SETTINGS_LOCK) }
            SettingsRow(
                FeatherGlobe, R.string.me_row_language,
                stringResource(if (s.lang == Lang.AR) R.string.language_arabic else R.string.language_english), "row_language",
            ) { onOpen(Routes.SETTINGS_LANGUAGE) }
            SettingsRow(FeatherLifeBuoy, R.string.me_row_help, "", "row_help", last = true) { onOpen(Routes.SETTINGS_HELP) }
        }
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, label: Int, value: String, tag: String, last: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.tap(onClick).fillMaxWidth().testTag(tag)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Slate, modifier = Modifier.size(20.dp))
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Icon(FeatherChevronRight, contentDescription = null, tint = TextDisabled, modifier = Modifier.size(18.dp))
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(ProgressTrack))
    }
}
