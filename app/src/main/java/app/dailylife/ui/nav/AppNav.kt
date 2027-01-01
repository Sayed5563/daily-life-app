package app.dailylife.ui.nav

import app.dailylife.run.runAround
import app.dailylife.wake.WakeIdeasCard
import androidx.navigation.NavHostController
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
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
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
import app.dailylife.run.StartScreen
import app.dailylife.run.HowScreen
import app.dailylife.run.TrainLiveScreen
import app.dailylife.core.train.Move as Exercise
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
import app.dailylife.me.WeekRow
import app.dailylife.me.WeekScreen
import app.dailylife.me.WeekViewModel
import app.dailylife.me.settings.SmoothScreen
import app.dailylife.ui.motion.Smooth
import app.dailylife.ui.theme.FollowTheSky
import java.time.DayOfWeek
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
    const val TRAIN_LIVE = "run/workout"
    const val TRAIN_HOW = "run/how/{id}"
    const val RUN_PLAN = "run/plan"
    const val RUN_LOG = "run/log"
    const val RUN_SETTINGS = "run/settings"
    const val RUN_START = "run/start"
    const val ME = "me"
    const val WEEK = "me/week"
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
    const val SETTINGS_SMOOTH = "settings/smooth"
    const val SETTINGS_LOOK = "settings/look"
    const val SETTINGS_SAVE = "settings/save"
    const val SETTINGS_FEATURES = "settings/features"
}

/** Screens that fill the whole display: no bottom bar. */
private val HiddenBar = setOf(Routes.SETUP, Routes.READING, Routes.THING_NEW, Routes.FOCUS_NEW, Routes.THING, Routes.RUN_LIVE, Routes.TRAIN_LIVE, Routes.WAKE_NEW, Routes.WAKE_EDIT)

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
class RouteRequest(val route: String) {
    /** Acted on. Kept here, because a change of language builds the pages anew, and a run must not start a second time. */
    internal var done = false
}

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
    val app = LocalContext.current.applicationContext as DailyLifeApp
    val container = app.container
    val latest by rememberUpdatedState(request)
    // Blank for the instant it takes to read what is saved. The request that decided it is not acted on twice.
    val start by produceState<String?>(null, container) {
        val asked = latest
        val route = startRoute(container, asked)
        // Reading is a first page itself; the others open on top of Today.
        if (asked?.route == Routes.READING) asked.done = true
        value = route
    }
    val hiddenNow by remember(container) { container.settings.settings.map { it.hidden }.distinctUntilChanged() }.collectAsState(null)
    val first = start ?: return Box(Modifier.fillMaxSize().room())
    val hidden = hiddenNow ?: return Box(Modifier.fillMaxSize().room())

    val nav = rememberNavController()
    val swipe = rememberSafeBack(nav)
    val backOwner = LocalOnBackPressedDispatcherOwner.current
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    var wakeTab by rememberSaveable { mutableStateOf(WakeTab.ALARMS) }
    var runNow by remember { mutableStateOf(false) }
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
        if (request != null && !request.done && request.route == Routes.READING) {
            request.done = true
            container.settings.setReadingShownNight(
                NightLock.nightKey(ZonedDateTime.now(container.clock).toLocalDateTime(), container.settings.settings.first().lock),
            )
            // The saved-settings reads above may resume on another thread; the controller needs the main one.
            withContext(Dispatchers.Main) { nav.navigate(Routes.READING) { launchSingleTop = true } }
        }
        if (request != null && !request.done && request.route == Notifications.ROUTE_WAKE) {
            request.done = true
            wakeTab = WakeTab.ALARMS
            toTab(Routes.WAKE)
        }
        if (request != null && !request.done && request.route == Notifications.ROUTE_FOCUS_START && Feature.FOCUS !in hidden) {
            request.done = true
            wakeTab = WakeTab.FOCUS
            toTab(Routes.WAKE)
            // Not tied to this page: the request counts as done, so a page built anew must not stop it halfway.
            app.appScope.launch { container.focus.startLast() }
        }
        if (request != null && !request.done && request.route == Notifications.ROUTE_RUN_START && Feature.RUNNING !in hidden) {
            request.done = true
            runNow = true
            toTab(Routes.RUN)
        }
        if (request != null && !request.done && request.route == Notifications.ROUTE_FOCUS) {
            request.done = true
            wakeTab = WakeTab.FOCUS
            toTab(Routes.WAKE)
        }
        if (request != null && !request.done && request.route == Notifications.ROUTE_RUN && Feature.RUNNING !in hidden) {
            request.done = true
            nav.navigate(Routes.RUN) { launchSingleTop = true; popUpTo(Routes.TODAY) }
            nav.navigate(Routes.RUN_LIVE) { launchSingleTop = true }
        }
    }
    LaunchedEffect(current) { Smooth.log.page(current, System.nanoTime()) }
    FollowTheSky(container)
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
            if (current !in HiddenBar) BottomBar(current, onSelect = { if (!swipe.pulling) toTab(it) })
        },
    ) { padding ->
        CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides swipe.forPages) {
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
            page(growth, nav, swipe, backOwner, Routes.SETUP) {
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
                    go { nav.navigate(Routes.TODAY) { popUpTo(Routes.SETUP) { inclusive = true } } }
                }
            }
            page(growth, nav, swipe, backOwner, Routes.TODAY) {
                val context = LocalContext.current.applicationContext
                val scope = rememberCoroutineScope()
                val timers = remember { TimeLimitController(context, container) }
                TodayScreen(
                    todayViewModel(container),
                    onSetCity = { open(Routes.SETTINGS_PRAYER) },
                    onOpenPrayerSettings = { open(Routes.SETTINGS_PRAYER) },
                    onAddThing = { open(Routes.THING_NEW) },
                    onEditThing = { open("today/thing/$it") },
                    onPlay = { scope.launch { timers.startGaming() } },
                    onStop = { scope.launch { timers.stop() } },
                    onStartThing = { scope.launch { timers.startThing(it) } },
                    onTicked = { scope.launch { timers.stopThing(it) } },
                    focusLine = { rememberFocusLine(container, it) },
                    onFocus = { id -> scope.launch { container.focus.start(id) }; wakeTab = WakeTab.FOCUS; go { toTab(Routes.WAKE) } },
                    morning = { now, prayer ->
                        if (now.dayOfWeek == DayOfWeek.SUNDAY && Feature.TODAY_WEEK !in hidden) WeekRow(weekViewModel(container)) { open(Routes.WEEK) }
                        val start = rememberStartOfDay(container.wake)
                        MorningCard(
                            now, start = if (!start.on || Feature.TODAY_START in hidden) null else ({ StartTop(start.close); prayer() }),
                            alarm = if (Feature.TODAY_ALARM in hidden) null else ({ today -> MorningAlarm(container.wake, today) { go { toTab(Routes.WAKE) } } }),
                            skips = { MorningSkips(container.wake) },
                            meals = if (Feature.MEALS in hidden || Feature.TODAY_MEALS in hidden) null else ({ MealsRow(mealsViewModel(container), it) { go { toTab(Routes.MEALS) } } }),
                            run = if (Feature.RUNNING in hidden || Feature.TODAY_RUN in hidden) null else ({
                                RunRow(runViewModel(container), onNow = { go { toTab(Routes.RUN); nav.navigate(Routes.RUN_LIVE) { launchSingleTop = true } } }) { go { toTab(Routes.RUN) } }
                            }),
                        )
                    },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.MEALS) {
                MealsScreen(
                    mealsViewModel(container), onAdvice = { open(Routes.MEALS_ADVICE) },
                    onFiles = { open(Routes.MEALS_FILES) },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.MEALS_ADVICE) { backStack ->
                MealsAdviceScreen(mealsViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.MEALS) })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.MEALS_FILES) { backStack ->
                MealsFilesScreen(mealsViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.MEALS) })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.RUN) {
                RunScreen(
                    runViewModel(container), onRun = { open(Routes.RUN_LIVE) },
                    onPlan = { open(Routes.RUN_PLAN) }, onLog = { open(Routes.RUN_LOG) },
                    onSettings = { open(Routes.RUN_SETTINGS) }, startNow = runNow, onStarted = { runNow = false }, onWorkout = { open(Routes.TRAIN_LIVE) }, onHow = { open(Routes.TRAIN_HOW.replace("{id}", it.name)) }, onFindStart = { open(Routes.RUN_START) },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.RUN_LIVE) { backStack ->
                RunLiveScreen(
                    runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) }), onDone = { back() }, onBack = { back() },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.TRAIN_LIVE) { backStack ->
                TrainLiveScreen(
                    runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) }), onDone = { back() }, onBack = { back() },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.TRAIN_HOW) { backStack ->
                HowScreen(Exercise.entries.firstOrNull { it.name == backStack.arguments?.getString("id") } ?: Exercise.PUSH) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.RUN_PLAN) { backStack ->
                RunPlanScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.RUN_LOG) { backStack ->
                RunLogScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.RUN_SETTINGS) { backStack ->
                RunSettingsScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) }), { open(Routes.RUN_START) }) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.RUN_START) { backStack ->
                StartScreen(runViewModel(container, remember(backStack) { nav.getBackStackEntry(Routes.RUN) })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.THING_NEW) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                ThingScreen(null, onSave = { go { vm.saveThing(it); back() } }, onDelete = {}, onBack = { back() })
            }
            page(growth, nav, swipe, backOwner, Routes.FOCUS_NEW) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                ThingScreen(null, onSave = { go { vm.saveThing(it); back() } }, onDelete = {}, onBack = { back() }, startFocus = true)
            }
            page(growth, nav, swipe, backOwner, Routes.THING) { backStack ->
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                val id = backStack.arguments?.getString("id")
                // Read once: deleting it must not empty the page while it slides away.
                val found by produceState<Pair<Thing?, Int>?>(null, id) {
                    val all = vm.allThings.first()
                    value = all.firstOrNull { it.id == id } to all.indexOfFirst { it.id == id }
                }
                val (thing, index) = found ?: return@page
                if (thing == null) {
                    LaunchedEffect(id) { back() }
                } else {
                    val context = LocalContext.current.applicationContext
                    val deleted = stringResource(R.string.msg_deleted)
                    val undo = stringResource(R.string.msg_undo)
                    ThingScreen(
                        thing, onSave = { go { vm.saveThing(it); back() } },
                        onDelete = {
                            vm.deleteThing(thing.id)
                            vm.viewModelScope.launch {
                                TimeLimitController(context, container).stopThing(thing.id)
                                if (container.focus.state.value.run?.thing == thing.id) container.focus.done()
                            }
                            messages.show(deleted, undo, "thing") { vm.restoreThing(thing, index) }
                            back()
                        },
                        onBack = { back() },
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
                    if (nav.currentDestination?.route == Routes.READING) nav.navigate(Routes.TODAY) { popUpTo(Routes.READING) { inclusive = true } }
                }
            }
            page(growth, nav, swipe, backOwner, Routes.ME) { MeScreen(meViewModel(container), container.wake, onOpen = { open(it) }) }
            page(growth, nav, swipe, backOwner, Routes.WAKE) {
                WakePage(
                    container.wake, onAdd = { open(Routes.WAKE_NEW) },
                    onEdit = { open("wake/edit/$it") },
                    onSettings = { open(Routes.WAKE_SETTINGS) }, first = wakeTab, onTab = { wakeTab = it },
                    focus = { FocusPage(container, { open("today/thing/$it") }) { open(Routes.FOCUS_NEW) } }, ideas = { WakeIdeasCard(container) },
                )
            }
            page(growth, nav, swipe, backOwner, Routes.WAKE_SETTINGS) { WakeSettingsScreen(container.wake, container.wakeSounds, { open("wake/$it") }) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_DEFAULTS) { WakeDefaultsScreen(container.wake, container.wakeSounds) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_PROFILES) { WakeProfilesScreen(container.wake) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_QUIET) { WakeQuietScreen(container.wake) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_LOOK) { WakeLookScreen(container.wake, container.wakeSounds) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_HISTORY) { WakeHistoryScreen(container.wake, { open(Routes.WAKE_LOG) }) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_LOG) { WakeLogScreen { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_NEW) { WakeEditScreen(container.wake, container.wakeSounds, null) { back() } }
            page(growth, nav, swipe, backOwner, Routes.WAKE_EDIT) { entry ->
                WakeEditScreen(container.wake, container.wakeSounds, entry.arguments?.getString("id")?.toIntOrNull() ?: 0) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_FEATURES) { FeaturesScreen(container) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_PRAYER) { PrayerSettingsScreen(meViewModel(container)) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_GAMING) { GamingScreen(meViewModel(container)) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_LOCK) { LockSettingsScreen(meViewModel(container)) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_LANGUAGE) { LanguageScreen(meViewModel(container)) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_LOOK) { LookScreen { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_SAVE) {
                val app = LocalContext.current.applicationContext as DailyLifeApp
                SaveScreen(viewModel(factory = viewModelFactory { initializer { SaveViewModel(Everything(app, container), container, app::refreshOutside) } })) { back() }
            }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_HELP) { HelpScreen({ open(Routes.SETTINGS_SMOOTH) }) { back() } }
            page(growth, nav, swipe, backOwner, Routes.SETTINGS_SMOOTH) { SmoothScreen { back() } }
            page(growth, nav, swipe, backOwner, Routes.WEEK) { WeekScreen(weekViewModel(container)) { back() } }
        }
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
private fun NavGraphBuilder.page(
    growth: Growth, nav: NavHostController, swipe: SafeBack, backOwner: OnBackPressedDispatcherOwner?, route: String, content: @Composable Here.(NavBackStackEntry) -> Unit,
) =
    composable(route) { entry ->
        CompositionLocalProvider(LocalGrow provides remember(entry) { GrowPlace(growth, entry.path) }, LocalOnBackPressedDispatcherOwner provides checkNotNull(backOwner)) {
            Box(Modifier.grown(growth, entry.id, transition).fillMaxSize().room().statusBarsPadding()) { remember(nav, entry, swipe) { Here(nav, entry, swipe) }.content(entry) }
        }
    }

/**
 * How a page opens and closes pages. A page can still be tapped while it moves away, and a save can end after its page has closed:
 * then it must do nothing. Otherwise a second tap closes the page below as well, in the end even Today, or opens a page with nothing
 * under it.
 */
private class Here(private val nav: NavHostController, private val entry: NavBackStackEntry, private val swipe: SafeBack) {
    /** Only while this page is the one on top, and no finger is pulling it away. */
    inline fun go(what: () -> Unit) { if (nav.currentBackStackEntry?.id == entry.id && !swipe.pulling) what() }
    fun back() = go { nav.popBackStack() }
    fun open(route: String) = go { nav.navigate(route) { launchSingleTop = true } }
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
): RunViewModel = viewModel(owner, factory = viewModelFactory { initializer { RunViewModel(container.runs, container.live, container.settings, container.clock, runAround(container), container.training) } })

@Composable
private fun weekViewModel(container: AppContainer): WeekViewModel = viewModel(factory = viewModelFactory { initializer { WeekViewModel(container) } })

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
