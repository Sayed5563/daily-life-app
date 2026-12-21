package app.dailylife.today

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt
import java.time.temporal.ChronoUnit
import app.dailylife.ui.motion.slideInPlace
import app.dailylife.ui.motion.SwapText
import app.dailylife.ui.motion.SwapButton
import app.dailylife.ui.motion.RollingText
import app.dailylife.ui.motion.Reveal
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.rememberLanguageSwitch
import app.dailylife.ui.LocalAppLanguage
import androidx.compose.runtime.key
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.settings.Lang
import app.dailylife.grow.formatCountdown
import app.dailylife.learn.LearnTodayCard
import app.dailylife.learn.LearnViewModel
import app.dailylife.programme.ProgrammeTodayCards
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.setup.PermissionGuide
import app.dailylife.setup.appNotificationSettingsIntent
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.components.GlassPill
import app.dailylife.ui.components.LightPill
import app.dailylife.ui.components.HeroCard
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.StatTile
import app.dailylife.ui.motion.LoadingGate
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.ScreenSkeleton
import app.dailylife.ui.motion.appearIn
import app.dailylife.ui.motion.pillContentColor
import app.dailylife.ui.motion.tap
import app.dailylife.ui.nav.FeatherBookOpen
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherMonitor
import app.dailylife.ui.nav.FeatherMoon
import app.dailylife.ui.nav.FeatherStar
import app.dailylife.ui.nav.FeatherZap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.OnHero
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.PrayerLight
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.Spacing
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.area
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.icon
import app.dailylife.ui.theme.screenTitle
import java.time.Duration
import java.time.format.DateTimeFormatter

private val PillShape = RoundedCornerShape(percent = 50)

/** Today as a dashboard: the next prayer, four tiles, the challenge and what is up next. [onOpenFullDay] opens the whole timeline. */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    onSetCity: () -> Unit,
    onOpenPrayerSettings: () -> Unit = {},
    onOpenFullDay: () -> Unit = {},
    programmes: ProgrammesViewModel? = null,
    onOpenRun: (String) -> Unit = {},
    learn: LearnViewModel? = null,
    onOpenLesson: (pathId: String, lessonId: String) -> Unit = { _, _ -> },
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    TodayTicker(vm)
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.recheckWarnings() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // The ticking state is reduced to what the screen as a whole needs; only the clocks read every second.
    val state by remember(vm) { vm.state.map { it.steady() }.distinctUntilChanged() }.collectAsState(vm.state.value.steady())
    // Placeholder shapes show at once; the content cross-fades in over them when it is ready.
    LoadingGate(state != null, placeholder = { Box(Modifier.fillMaxSize().background(Canvas)) { ScreenSkeleton(blocks = listOf(148.dp, 132.dp, 132.dp, 160.dp)) } }) {
        when (val s = state) {
            null -> Unit
            TodayState.NoPlace -> NoPlace(onSetCity)
            is TodayState.Ready -> Dashboard(vm, s.ui, onOpenPrayerSettings, onOpenFullDay, programmes, onOpenRun, learn, onOpenLesson)
        }
    }
}

/** The state without its seconds: unchanged from one tick to the next unless something on screen really changed. */
private fun TodayState?.steady(): TodayState? = when (this) {
    is TodayState.Ready -> TodayState.Ready(
        ui.copy(
            now = ui.now.truncatedTo(ChronoUnit.MINUTES), next = ui.next.copy(remaining = Duration.ZERO),
            progress = (ui.progress * 1000).roundToInt() / 1000f,
            challengeRemaining = ui.challengeRemaining?.let { if (it.isZero) it else CHALLENGE_RUNNING },
        ),
    )
    else -> this
}

private val CHALLENGE_RUNNING: Duration = Duration.ofSeconds(1)

@Composable
private fun NoPlace(onSetCity: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Canvas).padding(32.dp).testTag("today_no_place"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.today_no_place), style = MaterialTheme.typography.bodyLarge, color = Ink)
        PrimaryPill(stringResource(R.string.today_set_city), onSetCity, Modifier.testTag("today_set_city"))
    }
}

@Composable
private fun Dashboard(
    vm: TodayViewModel, ui: TodayUi, onOpenPrayerSettings: () -> Unit, onOpenFullDay: () -> Unit,
    programmes: ProgrammesViewModel?, onOpenRun: (String) -> Unit,
    learn: LearnViewModel?, onOpenLesson: (String, String) -> Unit,
) {
    val context = LocalContext.current
    var guide by remember { mutableStateOf(false) }

    val scroll = rememberScrollState()
    val header = rememberPrayerHeader(scroll)
    Column(
        Modifier.fillMaxSize().background(Canvas).verticalScroll(scroll).padding(horizontal = Spacing.Screen)
            .testTag("today_scroll"),
    ) {
        Header(ui, vm::setLanguage, Modifier.appearIn(0))
        ui.warnings.forEach { w ->
            WarningBanner(w) {
                when (w) {
                    Warning.ZONE_CHANGED -> onOpenPrayerSettings()
                    Warning.LOCK_OFF ->
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    Warning.NOTIFICATIONS_OFF -> context.startActivity(appNotificationSettingsIntent(context))
                    Warning.PERMISSIONS_MISSING -> guide = true
                }
            }
        }
        NextPrayerHero(vm, ui, header, Modifier.padding(top = 16.dp).appearIn(1))
        Tiles(ui.tiles, Modifier.padding(top = 12.dp).appearIn(2))
        ChallengeCard(vm, ui, Modifier.padding(top = 16.dp).appearIn(3))
        if (programmes != null) ProgrammeTodayCards(programmes, onOpenRun, Modifier.padding(top = 12.dp).appearIn(4))
        if (learn != null) LearnTodayCard(learn, onOpenLesson, Modifier.padding(top = 12.dp).appearIn(5))
        UpNextSection(vm, ui, onOpenFullDay, Modifier.padding(top = Spacing.Section).appearIn(6))
        Box(Modifier.height(Spacing.Section))
    }

    PrayerAskDialog(vm)
    if (guide) {
        Dialog(onDismissRequest = { guide = false }) {
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(Canvas).verticalScroll(rememberScrollState()).padding(16.dp)) {
                PermissionGuide(onDone = { guide = false; vm.recheckWarnings() })
            }
        }
    }
}

@Composable
private fun greeting(hour: Int): String = stringResource(
    when (hour) {
        in 4..11 -> R.string.today_greeting_morning
        in 12..17 -> R.string.today_greeting_afternoon
        else -> R.string.today_greeting_evening
    },
)

@Composable
private fun Header(ui: TodayUi, onLanguage: (Lang) -> Unit, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val date = ui.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    Row(
        modifier.fillMaxWidth().padding(top = 16.dp).testTag("today_header"),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting(ui.now.hour), style = MaterialTheme.typography.screenTitle, color = Ink)
            Text(date, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        val switch = rememberLanguageSwitch()
        PillSelector(
            options = Lang.entries, selected = LocalAppLanguage.current?.chosen ?: ui.lang, onSelect = { switch(it); onLanguage(it) },
            pillColor = Ink, cornerRadius = 50.dp,
            // Not clipped: a clip would also cut the 48 dp touch area down to the small pill.
            modifier = Modifier.background(Surface, PillShape).padding(2.dp),
            arrangement = Arrangement.spacedBy(0.dp), tag = { if (it == Lang.EN) "lang_en" else "lang_ar" },
        ) { lang, selected ->
            Text(
                stringResource(if (lang == Lang.EN) R.string.lang_en else R.string.lang_ar),
                style = MaterialTheme.typography.labelMedium,
                color = pillContentColor(selected, OnHero, InkSecondary),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Tiles(t: Tiles, modifier: Modifier = Modifier) {
    val none = stringResource(R.string.tile_gaming_none)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                FeatherMoon, Area.PRAYER, stringResource(R.string.tile_prayers),
                stringResource(R.string.tile_prayers_value, t.prayersMarked, t.prayerSlots),
                progress = if (t.prayerSlots > 0) t.prayersMarked.toFloat() / t.prayerSlots else null,
                modifier = Modifier.weight(1f).fillMaxHeight(), tag = "tile_prayers",
            )
            StatTile(
                FeatherZap, Area.FOCUS, stringResource(R.string.tile_focus),
                stringResource(R.string.today_minutes, t.focusDoneMin),
                progress = if (t.focusPlannedMin > 0) t.focusDoneMin.toFloat() / t.focusPlannedMin else null,
                modifier = Modifier.weight(1f).fillMaxHeight(), tag = "tile_focus",
                extra = if (t.focusPlannedMin > 0) stringResource(R.string.tile_focus_planned, t.focusPlannedMin) else null,
            )
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val over = t.gamingOverMin
            StatTile(
                FeatherMonitor, Area.GAMING, stringResource(R.string.tile_gaming),
                if (t.gamingPlanned) stringResource(R.string.tile_gaming_left, t.gamingLeftMin) else none,
                progress = if (t.gamingPlanned) t.gamingUsedMin.toFloat() / t.gamingAllowanceMin else null,
                modifier = Modifier.weight(1f).fillMaxHeight(), tag = "tile_gaming",
                extra = if (over > 0) stringResource(R.string.tile_gaming_over, over) else null,
                extraColor = Area.GAMING.strong,
            )
            StatTile(
                FeatherBookOpen, Area.READING, stringResource(R.string.tile_reading),
                pluralStringResource(R.plurals.tile_reading_pages, t.readingPagesToday, t.readingPagesToday),
                progress = t.readingPagesToday.toFloat() / READING_TARGET_PAGES,
                modifier = Modifier.weight(1f).fillMaxHeight(), tag = "tile_reading",
                extra = stringResource(R.string.tile_reading_target, READING_TARGET_PAGES),
            )
        }
    }
}

@Composable
private fun WarningBanner(w: Warning, onOpen: () -> Unit) {
    val (title, text, action) = when (w) {
        Warning.ZONE_CHANGED -> Triple(R.string.warn_zone_title, R.string.warn_zone_text, R.string.warn_zone_action)
        Warning.LOCK_OFF -> Triple(R.string.lock_off_warning_title, R.string.lock_off_warning_text, R.string.perm_open_settings)
        Warning.NOTIFICATIONS_OFF -> Triple(R.string.warn_notif_title, R.string.warn_notif_text, R.string.perm_allow)
        Warning.PERMISSIONS_MISSING -> Triple(R.string.warn_perms_title, R.string.warn_perms_text, R.string.perm_open_settings)
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(RowShapeA).background(Area.AMBER.tint).padding(16.dp).testTag("warning_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = Ink)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        PrimaryPill(stringResource(action), onOpen, Modifier.testTag("banner_action_${w.name}"))
    }
}

@Composable
private fun ChallengeCard(vm: TodayViewModel, ui: TodayUi, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    AnimatedContent(
        ui.challenge.done, modifier, label = "challengeDone",
        transitionSpec = { fadeIn(motion.tween(Motion.SCREEN)) togetherWith fadeOut(motion.tween(Motion.QUICK)) using SizeTransform(clip = false) { _, _ -> motion.tween(Motion.SCREEN) } },
    ) { done -> if (done) ChallengeDone() else ChallengeOpen(vm, ui) }
}

@Composable
private fun ChallengeDone() {
    AppCard(Modifier.fillMaxWidth().testTag("challenge_done"), RowShapeA) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCircle(FeatherCheck, Area.GROW, 36.dp)
            Text(stringResource(R.string.challenge_done_row), style = MaterialTheme.typography.titleMedium, color = Area.GROW.strong)
        }
    }
}

@Composable
private fun ChallengeOpen(vm: TodayViewModel, ui: TodayUi) {
    HeroCard(Area.GROW, Modifier.fillMaxWidth().testTag("challenge_card")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(FeatherStar, null, tint = OnHero, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.challenge_title), style = MaterialTheme.typography.labelLarge, color = OnHero)
            }
            SwapText(ui.challenge.key, ui.challenge.text(LocalAppLanguage.current?.shown ?: ui.lang)) {
                Text(it, style = MaterialTheme.typography.cardTitle, color = OnHero, modifier = Modifier.testTag("challenge_text"))
            }
            val remaining = ui.challengeRemaining
            Reveal(remaining != null) {
                if (remaining?.isZero == true) {
                    Text(
                        stringResource(R.string.challenge_time_up), style = MaterialTheme.typography.titleLarge, color = OnHero,
                        modifier = Modifier.testTag("challenge_countdown"),
                    )
                } else {
                    ChallengeClock(vm)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SwapButton(remaining != null) { running ->
                    if (running) {
                        LightPill(stringResource(R.string.challenge_done), Area.GROW, vm::finishChallenge, Modifier.testTag("challenge_finish"), haptic = true)
                    } else {
                        LightPill(stringResource(R.string.challenge_start), Area.GROW, vm::startChallenge, Modifier.testTag("challenge_start"), haptic = true)
                    }
                }
                if (ui.challenge.entry == null) GlassPill(
                    stringResource(R.string.challenge_another), vm::anotherIdea, Modifier.testTag("challenge_another"),
                )
            }
        }
    }
}

/** The running timer; it alone reads the ticking state. */
@Composable
private fun ChallengeClock(vm: TodayViewModel) {
    val state by vm.state.collectAsState()
    val left = (state as? TodayState.Ready)?.ui?.challengeRemaining ?: return
    RollingText(formatCountdown(left), MaterialTheme.typography.titleLarge, OnHero, Modifier.testTag("challenge_countdown"))
}

@Composable
private fun UpNextSection(vm: TodayViewModel, ui: TodayUi, onOpenFullDay: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.up_next_title), style = MaterialTheme.typography.cardTitle, color = Ink)
            Row(
                Modifier.tap(onOpenFullDay, focusShape = PillShape).padding(vertical = 8.dp).testTag("full_day_link"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(R.string.full_day_link), style = MaterialTheme.typography.labelLarge,
                    color = Area.PRAYER.strong, fontWeight = FontWeight.SemiBold,
                )
                Icon(FeatherChevronRight, null, tint = Area.PRAYER.strong, modifier = Modifier.size(16.dp))
            }
        }
        when (val next = ui.upNext) {
            is UpNext.Items -> Column(Modifier.testTag("up_next"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                next.items.forEachIndexed { i, item ->
                    key(item.motionKey()) { Box(Modifier.appearIn(i).slideInPlace()) { UpNextRow(vm, ui, item) } }
                }
            }
            is UpNext.DayDone -> AppCard(Modifier.fillMaxWidth().testTag("day_done"), RowShapeA) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconCircle(FeatherMoon, Area.PRAYER, 40.dp)
                    Column {
                        Text(stringResource(R.string.day_done_title), style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(
                            stringResource(R.string.day_done_fajr, next.tomorrowFajr.format(Clock24)),
                            style = MaterialTheme.typography.bodyMedium, color = InkSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpNextRow(vm: TodayViewModel, ui: TodayUi, item: TimelineItem) {
    when (item) {
        is TimelineItem.Prayer -> {
            val slot = item.slot.slot
            val onTime = ui.prayed[slot]
            val available = !ui.now.isBefore(item.start)
            AppCard(
                Modifier.tap({ vm.onPrayerTap(slot) }, enabled = available, haptic = true).fillMaxWidth().testTag("prayer_${slot.name}"),
                RowShapeA,
            ) {
                Row(Modifier.padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconCircle(FeatherMoon, Area.PRAYER)
                    Column(Modifier.weight(1f)) {
                        Text(slotName(slot), style = MaterialTheme.typography.titleMedium, color = Ink)
                        Text(item.start.format(Clock24), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    CheckCircle(
                        onTime != null, if (onTime == false) PrayerLight else Area.PRAYER.strong, OnHero,
                        if (available) Area.PRAYER.strong else InkMuted, Modifier.testTag("prayer_check_${slot.name}"),
                    )
                }
            }
        }
        is TimelineItem.Planned -> {
            val block = item.block
            val done = block.id in ui.done
            AppCard(Modifier.fillMaxWidth().testTag("block_${block.id}"), RowShapeA) {
                Row(Modifier.padding(horizontal = Spacing.RowInnerH, vertical = Spacing.RowInnerV), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconCircle(block.kind.icon(), block.kind.area())
                    Column(Modifier.weight(1f)) {
                        Text(
                            blockName(block), style = MaterialTheme.typography.titleMedium,
                            color = if (done) InkMuted else Ink, textDecoration = if (done) TextDecoration.LineThrough else null,
                        )
                        Text(
                            "${item.start.format(Clock24)} · ${stringResource(R.string.today_minutes, block.durationMinutes)}",
                            style = MaterialTheme.typography.bodySmall, color = InkSecondary,
                        )
                    }
                    CheckCircle(done, Ink, OnHero, InkMuted, Modifier.tap({ vm.toggleDone(block) }, haptic = true, focusShape = CircleShape).testTag("check_${block.id}"))
                }
            }
        }
    }
}
