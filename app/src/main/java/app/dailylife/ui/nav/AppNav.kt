package app.dailylife.ui.nav

import kotlinx.coroutines.delay
import app.dailylife.today.rememberStartOfDay
import app.dailylife.today.StartTop
import app.dailylife.ui.motion.grown
import app.dailylife.ui.motion.LocalGrow
import app.dailylife.ui.motion.GrowPlace
import app.dailylife.ui.motion.Growth
import app.dailylife.today.MorningSkips
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import app.dailylife.wake.WakeHistoryScreen
import app.dailylife.wake.WakeLookScreen
import app.dailylife.wake.WakeQuietScreen
import app.dailylife.wake.WakeProfilesScreen
import app.dailylife.wake.WakeDefaultsScreen
import app.dailylife.wake.WakeSettingsScreen
import app.dailylife.wake.WakePage
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.AccentText
import app.dailylife.ui.theme.AccentSoft
import app.dailylife.ui.motion.tap
import app.dailylife.ui.motion.PillGroup
import app.dailylife.core.settings.Feature
import app.dailylife.focus.FocusPage
import app.dailylife.focus.rememberFocusLine
import app.dailylife.me.settings.FeaturesScreen
import app.dailylife.wake.WakeTab
import androidx.compose.runtime.saveable.rememberSaveable
import app.dailylife.ui.motion.MotionPrefs
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.scaleIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.dailylife.limit.TimeLimitController
import kotlinx.coroutines.launch
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.lock.NightLock
import app.dailylife.me.MeScreen
import app.dailylife.me.MeViewModel
import app.dailylife.me.settings.HelpScreen
import app.dailylife.me.settings.LanguageScreen
import app.dailylife.me.settings.LookScreen
import app.dailylife.save.Everything
import app.dailylife.save.SaveScreen
import app.dailylife.save.SaveViewModel
import app.dailylife.me.settings.LockSettingsScreen
import app.dailylife.me.settings.PrayerSettingsScreen
import app.dailylife.reading.NightReadingScreen
import app.dailylife.reading.ReadingViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.setup.SetupFlow
import app.dailylife.setup.SetupViewModel
import app.dailylife.today.SystemChecks
import app.dailylife.today.ThingScreen
import app.dailylife.core.things.Thing
import app.dailylife.me.settings.GamingScreen
import app.dailylife.today.TodayScreen
import app.dailylife.meals.MealsAdviceScreen
import app.dailylife.meals.MealsRow
import app.dailylife.meals.MealsFilesScreen
import app.dailylife.meals.MealsScreen
import app.dailylife.meals.MealsViewModel
import app.dailylife.today.MorningCard
import app.dailylife.today.MorningAlarm
import app.dailylife.today.TodayViewModel
import app.dailylife.alarm.Notifications
import app.dailylife.run.RunLiveScreen
import app.dailylife.run.RunLogScreen
import app.dailylife.run.RunPlanScreen
import app.dailylife.run.RunRow
import app.dailylife.run.RunScreen
import app.dailylife.run.RunSettingsScreen
import app.dailylife.run.RunViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.dailylife.R
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.CompositionLocalProvider
import app.dailylife.ui.motion.LocalMessages
import app.dailylife.wake.WakeEditScreen
import app.dailylife.wake.WakeLogScreen
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.MessageHostView
import app.dailylife.ui.motion.pillContentColor
import app.dailylife.ui.motion.rememberMessageHost
import app.dailylife.ui.theme.upwardShadow
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.room
import app.dailylife.ui.theme.InkMuted
import androidx.compose.ui.text.font.FontWeight
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Surface

object Routes {
    const val TODAY = "today"
    const val THING_NEW = "today/thing"
    const val THING = "today/thing/{id}"
    const val MEALS = "meals"
    const val MEALS_ADVICE = "meals/advice"
    const val MEALS_FILES = "meals/files"
    const val RUN = "run"
    const val RUN_LIVE = "run/now"
    const val RUN_PLAN = "run/plan"
    const val RUN_LOG = "run/log"
    const val RUN_SETTINGS = "run/settings"
    const val ME = "me"
    const val READING = "reading"
    const val SETUP = "setup"
    const val WAKE = "wake"
    const val WAKE_NEW = "wake/new"
    const val FOCUS_NEW = "today/focus"
    const val WAKE_EDIT = "wake/edit/{id}"
    const val WAKE_SETTINGS = "wake/settings"
    const val WAKE_LOG = "wake/log"
    const val WAKE_DEFAULTS = "wake/defaults"
    const val WAKE_PROFILES = "wake/profiles"
    const val WAKE_QUIET = "wake/quiet"
    const val WAKE_LOOK = "wake/look"
    const val WAKE_HISTORY = "wake/history"
    const val SETTINGS_PRAYER = "settings/prayer"
    const val SETTINGS_GAMING = "settings/gaming"
    const val SETTINGS_LOCK = "settings/lock"
    const val SETTINGS_LANGUAGE = "settings/language"
    const val SETTINGS_HELP = "settings/help"
    const val SETTINGS_LOOK = "settings/look"
    const val SETTINGS_SAVE = "settings/save"
    const val SETTINGS_FEATURES = "settings/features"
}

/** Screens that fill the whole display: no bottom bar. */
private val HiddenBar = setOf(Routes.SETUP, Routes.READING, Routes.THING_NEW, Routes.FOCUS_NEW, Routes.THING, Routes.RUN_LIVE, Routes.WAKE_NEW, Routes.WAKE_EDIT)

/** Pages that come up from below, like a sheet, and go back down. */
private val Sheets = setOf(Routes.WAKE_NEW, Routes.WAKE_EDIT)

/** [feature]: hidden with it, and never without one. */
private class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector, val feature: Feature? = null)

private val Tabs = listOf(
    Tab(Routes.TODAY, R.string.tab_today, FeatherSun),
    Tab(Routes.WAKE, R.string.tab_alarm, FeatherAlarm),
    Tab(Routes.MEALS, R.string.tab_meals, FeatherFood, Feature.MEALS),
    Tab(Routes.RUN, R.string.tab_run, FeatherRun, Feature.RUNNING),
    Tab(Routes.ME, R.string.tab_me, FeatherUser),
)

/** A request from outside (a notification, the block screen) to open a screen; each one is a new object. */
class RouteRequest(val route: String)

/**
 * The first screen is decided once, from what is saved: setup if it is not done; night reading when asked for,
 * or by itself once per night inside the bedtime window; otherwise Today.
 */
private suspend fun startRoute(container: AppContainer, request: RouteRequest?): String {
    val s = container.settings.settings.first()
    val now = ZonedDateTime.now(container.clock)
    val night = NightLock.nightKey(now.toLocalDateTime(), s.lock)
    val asked = request?.route == Routes.READING
    val byItself = s.setupDone && NightLock.inWindow(now.toLocalTime(), s.lock) &&
        container.settings.readingShownNight.first() != night
    return when {
        asked || byItself -> {
            container.settings.setReadingShownNight(night)
            Routes.READING
        }
        s.setupDone -> Routes.TODAY
        else -> Routes.SETUP
    }
}

@Composable
fun AppNav(request: RouteRequest? = null) {
    val container = (LocalContext.current.applicationContext as DailyLifeApp).container
    val latest by rememberUpdatedState(request)
    // Blank for the instant it takes to read what is saved. The request that decided it is not acted on twice.
    var handled by remember { mutableStateOf<RouteRequest?>(null) }
    val start by produceState<String?>(null, container) {
        val asked = latest
        val route = startRoute(container, asked)
        // Reading is a first page itself; the run opens on top of Today.
        if (asked?.route != Notifications.ROUTE_RUN && asked?.route != Notifications.ROUTE_FOCUS) handled = asked
        value = route
    }
    val hiddenNow by remember(container) { container.settings.settings.map { it.hidden }.distinctUntilChanged() }.collectAsState(null)
    val first = start ?: return Box(Modifier.fillMaxSize().room())
    val hidden = hiddenNow ?: return Box(Modifier.fillMaxSize().room())

    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    var wakeTab by rememberSaveable { mutableStateOf(WakeTab.ALARMS) }
    val toTab = { route: String ->
        nav.navigate(route) {
            // Today is always the base of the tab stack, whether or not setup came first.
            popUpTo(Routes.TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // A later request (the app was already open) goes straight to night reading.
    LaunchedEffect(request) {
        if (request != null && request !== handled && request.route == Routes.READING) {
            handled = request
            container.settings.setReadingShownNight(
                NightLock.nightKey(ZonedDateTime.now(container.clock).toLocalDateTime(), container.settings.settings.first().lock),
            )
            // The saved-settings reads above may resume on another thread; the controller needs the main one.
            withContext(Dispatchers.Main) { nav.navigate(Routes.READING) { launchSingleTop = true } }
        }
        if (request != null && request !== handled && request.route == Notifications.ROUTE_FOCUS) {
            handled = request
            wakeTab = WakeTab.FOCUS
            toTab(Routes.WAKE)
        }
        if (request != null && request !== handled && request.route == Notifications.ROUTE_RUN && Feature.RUNNING !in hidden) {
            handled = request
            nav.navigate(Routes.RUN) { launchSingleTop = true; popUpTo(Routes.TODAY) }
            nav.navigate(Routes.RUN_LIVE) { launchSingleTop = true }
        }
    }
    val messages = rememberMessageHost()
    val motion = LocalMotion.current
    val growth = remember { Growth() }
    // A copy that is due is made when the app has settled, in case the phone does not let the daily look happen.
    LaunchedEffect(Unit) {
        delay(AUTO_SAVE_WAIT_MS)
        container.autoSave.run()
    }
    CompositionLocalProvider(LocalMessages provides messages, LocalHidden provides hidden) {
    Scaffold(
        containerColor = Canvas,
        snackbarHost = { MessageHostView(messages) },
        bottomBar = {
            if (current !in HiddenBar) BottomBar(current, onSelect = toTab)
        },
    ) { padding ->
        NavHost(
            nav, startDestination = first, modifier = Modifier.padding(bottom = padding.calculateBottomPadding()).consumeWindowInsets(PaddingValues(bottom = padding.calculateBottomPadding())),
            enterTransition = {
                if (opensFromCard(growth, motion)) EnterTransition.None
                else if (targetState.destination.route in Sheets) sheetUp(motion) else if (isTabChange()) tabEnter(motion) else pageEnter(motion)
            },
            exitTransition = {
                if (opensFromCard(growth, motion)) stay(motion, Motion.GROW)
                else if (targetState.destination.route in Sheets) stay(motion) else if (isTabChange()) tabExit(motion) else pageCovered(motion)
            },
            popEnterTransition = {
                if (growth.closes(initialState.id, targetState.path) || initialState.destination.route in Sheets) EnterTransition.None
                else if (isTabChange()) tabEnter(motion) else pageUncovered(motion)
            },
            popExitTransition = {
                if (growth.closes(initialState.id, targetState.path)) stay(motion, Motion.GROW)
                else if (initialState.destination.route in Sheets) sheetDown(motion) else if (isTabChange()) tabExit(motion) else pageExit(motion)
            },
        ) {
            page(growth, Routes.SETUP) {
                val context = LocalContext.current.applicationContext
                val vm = viewModel<SetupViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            SetupViewModel(
                                finder = container.locationFinder,
                                loadApps = container.installedApps,
                                settings = container.settings,
                                plan = container.plan,
                                reschedule = { AlarmScheduler(context, container).rescheduleAll() },
                                clock = container.clock,
                            )
                        }
                    },
                )
                SetupFlow(vm) {
                    nav.navigate(Routes.TODAY) { popUpTo(Routes.SETUP) { inclusive = true } }
                }
            }
            page(growth, Routes.TODAY) {
                val context = LocalContext.current.applicationContext
                val scope = rememberCoroutineScope()
                val timers = remember { TimeLimitController(context, container) }
                TodayScreen(
                    todayViewModel(container),
                    onSetCity = { nav.navigate(Routes.SETTINGS_PRAYER) },
                    onOpenPrayerSettings = { nav.navigate(Routes.SETTINGS_PRAYER) },
                    onAddThing = { nav.navigate(Routes.THING_NEW) { launchSingleTop = true } },
                    onEditThing = { nav.navigate("today/thing/$it") { launchSingleTop = true } },
                    onPlay = { scope.launch { timers.startGaming() } },
                    onStop = { scope.launch { timers.stop() } },
                    onStartThing = { scope.launch { timers.startThing(it) } },
                    onTicked = { scope.launch { timers.stopThing(it) } },
                    focusLine = { rememberFocusLine(container, it) },
                    onFocus = { id -> scope.launch { container.focus.start(id) }; wakeTab = WakeTab.FOCUS; toTab(Routes.WAKE) },
                    morning = { now, prayer ->
                        val start = rememberStartOfDay(container.wake)
                        MorningCard(
                            now, start = if (!start.on || Feature.TODAY_START in hidden) null else ({ StartTop(start.close); prayer() }),
                            alarm = if (Feature.TODAY_ALARM in hidden) null else ({ today -> MorningAlarm(container.wake, today) { toTab(Routes.WAKE) } }),
                            skips = { MorningSkips(container.wake) },
                            meals = if (Feature.MEALS in hidden || Feature.TODAY_MEALS in hidden) null else ({ MealsRow(mealsViewModel(container), it) { toTab(Routes.MEALS) } }),
                            run = if (Feature.RUNNING in hidden || Feature.TODAY_RUN in hidden) null else ({
                                RunRow(runViewModel(container), onNow = { toTab(Routes.RUN); nav.navigate(Routes.RUN_LIVE) { launchSingleTop = true } }) { toTab(Routes.RUN) }
                            }),
                        )
                    },
                )
            }
            page(growth, Routes.MEALS) {
                MealsScreen(
                    mealsViewModel(container), onAdvice = { nav.navigate(Routes.MEALS_ADVICE) { launchSingleTop = true } },
                    onFiles = { nav.navigate(Routes.MEALS_FILES) { launchSingleTop = true } },
                )
            }
            page(growth, Routes.MEALS_ADVICE) { backStack ->
                MealsAdviceScreen(mealsViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.MEALS) })) { nav.popBackStack() }
            }
            page(growth, Routes.MEALS_FILES) { backStack ->
                MealsFilesScreen(mealsViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.MEALS) })) { nav.popBackStack() }
            }
            page(growth, Routes.RUN) {
                RunScreen(
                    runViewModel(container), onRun = { nav.navigate(Routes.RUN_LIVE) { launchSingleTop = true } },
                    onPlan = { nav.navigate(Routes.RUN_PLAN) { launchSingleTop = true } }, onLog = { nav.navigate(Routes.RUN_LOG) { launchSingleTop = true } },
                    onSettings = { nav.navigate(Routes.RUN_SETTINGS) { launchSingleTop = true } },
                )
            }
            page(growth, Routes.RUN_LIVE) { backStack ->
                RunLiveScreen(
                    runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) }), onDone = { nav.popBackStack() }, onBack = { nav.popBackStack() },
                )
            }
            page(growth, Routes.RUN_PLAN) { backStack ->
                RunPlanScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { nav.popBackStack() }
            }
            page(growth, Routes.RUN_LOG) { backStack ->
                RunLogScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { nav.popBackStack() }
            }
            page(growth, Routes.RUN_SETTINGS) { backStack ->
                RunSettingsScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { nav.popBackStack() }
            }
            page(growth, Routes.THING_NEW) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                ThingScreen(null, onSave = { vm.saveThing(it); nav.popBackStack() }, onDelete = {}, onBack = { nav.popBackStack() })
            }
            page(growth, Routes.FOCUS_NEW) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                ThingScreen(null, onSave = { vm.saveThing(it); nav.popBackStack() }, onDelete = {}, onBack = { nav.popBackStack() }, startFocus = true)
            }
            page(growth, Routes.THING) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                val id = backStack.arguments?.getString("id")
                // Read once: deleting it must not empty the page while it slides away.
                val found by produceState<Pair<Thing?, Int>?>(null, id) {
                    val all = vm.allThings.first()
                    value = all.firstOrNull { it.id == id } to all.indexOfFirst { it.id == id }
                }
                val (thing, index) = found ?: return@page
                if (thing == null) {
                    LaunchedEffect(id) { nav.popBackStack() }
                } else {
                    val context = LocalContext.current.applicationContext
                    val deleted = stringResource(R.string.msg_deleted)
                    val undo = stringResource(R.string.msg_undo)
                    ThingScreen(
                        thing, onSave = { vm.saveThing(it); nav.popBackStack() },
                        onDelete = {
                            vm.deleteThing(thing.id)
                            vm.viewModelScope.launch {
                                TimeLimitController(context, container).stopThing(thing.id)
                                if (container.focus.state.value.run?.thing == thing.id) container.focus.done()
                            }
                            messages.show(deleted, undo, "thing") { vm.restoreThing(thing, index) }
                            nav.popBackStack()
                        },
                        onBack = { nav.popBackStack() },
                    )
                }
            }
            composable(Routes.READING) {
                val vm = viewModel<ReadingViewModel>(
                    factory = viewModelFactory {
                        initializer {
                            ReadingViewModel(container.library, container.logs, container.settings, container.clock)
                        }
                    },
                )
                NightReadingScreen(vm, container.clock) {
                    nav.navigate(Routes.TODAY) { popUpTo(Routes.READING) { inclusive = true } }
                }
            }
            page(growth, Routes.ME) { MeScreen(meViewModel(container), container.wake, onOpen = { nav.navigate(it) }) }
            page(growth, Routes.WAKE) {
                WakePage(
                    container.wake, onAdd = { nav.navigate(Routes.WAKE_NEW) { launchSingleTop = true } },
                    onEdit = { nav.navigate("wake/edit/$it") { launchSingleTop = true } },
                    onSettings = { nav.navigate(Routes.WAKE_SETTINGS) { launchSingleTop = true } }, first = wakeTab, onTab = { wakeTab = it },
                    focus = { FocusPage(container, { nav.navigate("today/thing/$it") { launchSingleTop = true } }) { nav.navigate(Routes.FOCUS_NEW) { launchSingleTop = true } } },
                )
            }
            page(growth, Routes.WAKE_SETTINGS) { WakeSettingsScreen(container.wake, container.wakeSounds, { nav.navigate("wake/$it") { launchSingleTop = true } }) { nav.popBackStack() } }
            page(growth, Routes.WAKE_DEFAULTS) { WakeDefaultsScreen(container.wake, container.wakeSounds) { nav.popBackStack() } }
            page(growth, Routes.WAKE_PROFILES) { WakeProfilesScreen(container.wake) { nav.popBackStack() } }
            page(growth, Routes.WAKE_QUIET) { WakeQuietScreen(container.wake) { nav.popBackStack() } }
            page(growth, Routes.WAKE_LOOK) { WakeLookScreen(container.wake, container.wakeSounds) { nav.popBackStack() } }
            page(growth, Routes.WAKE_HISTORY) { WakeHistoryScreen(container.wake, { nav.navigate(Routes.WAKE_LOG) { launchSingleTop = true } }) { nav.popBackStack() } }
            page(growth, Routes.WAKE_LOG) { WakeLogScreen { nav.popBackStack() } }
            page(growth, Routes.WAKE_NEW) { WakeEditScreen(container.wake, container.wakeSounds, null) { nav.popBackStack() } }
            page(growth, Routes.WAKE_EDIT) { entry ->
                WakeEditScreen(container.wake, container.wakeSounds, entry.arguments?.getString("id")?.toIntOrNull() ?: 0) { nav.popBackStack() }
            }
            page(growth, Routes.SETTINGS_FEATURES) { FeaturesScreen(container) { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_PRAYER) { PrayerSettingsScreen(meViewModel(container)) { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_GAMING) { GamingScreen(meViewModel(container)) { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_LOCK) { LockSettingsScreen(meViewModel(container)) { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_LANGUAGE) { LanguageScreen(meViewModel(container)) { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_LOOK) { LookScreen { nav.popBackStack() } }
            page(growth, Routes.SETTINGS_SAVE) {
                val app = LocalContext.current.applicationContext as DailyLifeApp
                SaveScreen(viewModel(factory = viewModelFactory { initializer { SaveViewModel(Everything(app, container), container, app::refreshOutside) } })) { nav.popBackStack() }
            }
            page(growth, Routes.SETTINGS_HELP) { HelpScreen { nav.popBackStack() } }
        }
    }
    }
}

/** Screens that swap in place instead of sliding: the two tabs, and the two that hand over to Today. */
private val InPlace = Tabs.map { it.route }.toSet() + setOf(Routes.SETUP, Routes.READING)

private typealias Move = AnimatedContentTransitionScope<NavBackStackEntry>

/** Both ends are in-place screens, or a tab was pressed from inside another tab's page. */
private fun Move.isTabChange(): Boolean {
    val from = initialState.destination.route
    val to = targetState.destination.route
    if (from in InPlace && to in InPlace) return true
    return Tabs.none { it.route == from } && to in InPlace && from.tab() != to.tab()
}

private fun String?.tab(): String? = when {
    this == null -> null
    startsWith("settings/") -> Routes.ME
    else -> substringBefore('/')
}

// Tabs fade through: the old one is gone (90 ms) before the new one appears (210 ms, from 98 %).
private fun tabEnter(m: MotionPrefs): EnterTransition {
    val spec = tween<Float>(m.ms(Motion.TAB_IN), m.ms(Motion.TAB_OUT), Motion.EaseOut)
    return fadeIn(spec) + scaleIn(spec, initialScale = 0.98f)
}

private fun tabExit(m: MotionPrefs): ExitTransition = fadeOut(tween(m.ms(Motion.TAB_OUT), easing = Motion.EaseOut))

// A sheet comes up over the page below, which stays where it is.
private fun Move.sheetUp(m: MotionPrefs) = slideIntoContainer(SlideDirection.Up, tween(m.screen, easing = Motion.EaseOut))
private fun Move.sheetDown(m: MotionPrefs) = slideOutOfContainer(SlideDirection.Down, tween(m.screen, easing = Motion.EaseOut))
private fun stay(m: MotionPrefs, ms: Int = Motion.SCREEN): ExitTransition = fadeOut(tween(m.ms(1), m.ms(ms)))

// Pages slide over from the end side (the left in Arabic) and back out the same way; the page below shifts a little.
private fun Move.pageEnter(m: MotionPrefs) = slideIntoContainer(SlideDirection.Start, tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageCovered(m: MotionPrefs) =
    slideOutOfContainer(SlideDirection.Start, tween(m.screen, easing = Motion.EaseOut)) { it / 5 } + fadeOut(tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageUncovered(m: MotionPrefs) =
    slideIntoContainer(SlideDirection.End, tween(m.screen, easing = Motion.EaseOut)) { it / 5 } + fadeIn(tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageExit(m: MotionPrefs) = slideOutOfContainer(SlideDirection.End, tween(m.screen, easing = Motion.EaseOut))

/** A screen on the app's own background, so while pages slide the one below never shows through. */
private fun NavGraphBuilder.page(growth: Growth, route: String, content: @Composable (NavBackStackEntry) -> Unit) =
    composable(route) { entry ->
        CompositionLocalProvider(LocalGrow provides remember(entry) { GrowPlace(growth, entry.path) }) {
            Box(Modifier.grown(growth, entry.id, transition).fillMaxSize().room().statusBarsPadding()) { content(entry) }
        }
    }

/** The route with its argument filled in, as it is asked for. */
private val NavBackStackEntry.path: String get() = destination.route.orEmpty().replace("{id}", arguments?.getString("id").orEmpty())

private const val AUTO_SAVE_WAIT_MS = 5_000L

/** A page that is not a tab comes out of the card that opens it, when that card is there and the phone is fast enough. */
private fun Move.opensFromCard(growth: Growth, m: MotionPrefs): Boolean =
    growth.opens(targetState.id, initialState.path, targetState.path, allowed = !m.reduced && !m.lite)

@Composable
private fun todayViewModel(
    container: AppContainer,
    owner: androidx.lifecycle.ViewModelStoreOwner = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current!!,
): TodayViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(
        owner,
        factory = viewModelFactory {
            initializer {
                TodayViewModel(
                    settings = container.settings,
                    plan = container.plan,
                    logs = container.logs,
                    clock = container.clock,
                    session = container.challengeSession,
                    checks = SystemChecks.android(context),
                )
            }
        },
    )
}

@Composable
private fun mealsViewModel(
    container: AppContainer,
    owner: androidx.lifecycle.ViewModelStoreOwner = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current!!,
): MealsViewModel = viewModel(owner, factory = viewModelFactory { initializer { MealsViewModel(container.meals, container.settings, container.clock) } })

@Composable
private fun runViewModel(
    container: AppContainer,
    owner: androidx.lifecycle.ViewModelStoreOwner = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current!!,
): RunViewModel = viewModel(owner, factory = viewModelFactory { initializer { RunViewModel(container.runs, container.live, container.settings, container.clock) } })

@Composable
private fun meViewModel(container: AppContainer): MeViewModel {
    val context = LocalContext.current.applicationContext
    return viewModel(
        factory = viewModelFactory {
            initializer {
                MeViewModel(
                    settings = container.settings,
                    logs = container.logs,
                    plan = container.plan,
                    finder = container.locationFinder,
                    loadApps = container.installedApps,
                    reschedule = { AlarmScheduler(context, container).rescheduleAll() },
                    clock = container.clock,
                    importAdhan = app.dailylife.adhan.AdhanFile(context)::import,
                )
            }
        },
    )
}

/** The tabs the user has not hidden: they share the width between them. */
@Composable
internal fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    val hidden = LocalHidden.current
    val tabs = Tabs.filter { it.feature == null || it.feature !in hidden }
    val active = tabs.firstOrNull { it.route == current.tab() }
    Column(Modifier.fillMaxWidth().upwardShadow().background(Surface)) {
        // One warm pill behind the selected tab's icon slides to the chosen one.
        PillGroup(active, AccentSoft, 50.dp, Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { tab ->
                    val selected = tab == active
                    Column(
                        Modifier.weight(1f).tap({ onSelect(tab.route) }, haptic = true, role = Role.Tab).semantics { this.selected = selected }
                            .padding(vertical = 10.dp).testTag("tab_${tab.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(54.dp, 32.dp).pillOption(tab), contentAlignment = Alignment.Center) {
                            Icon(tab.icon, contentDescription = null, tint = pillContentColor(selected, AccentText, InkMuted), modifier = Modifier.size(22.dp))
                        }
                        Text(
                            stringResource(tab.label), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = pillContentColor(selected, Ink, InkSecondary),
                            // Marks the selected tab for tests: "tab_<route>_selected" exists only on the chosen tab.
                            modifier = if (selected) Modifier.testTag("tab_${tab.route}_selected") else Modifier,
                        )
                    }
                }
            }
        }
    }
}
