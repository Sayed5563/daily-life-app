package app.dailylife.ui.nav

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.dailylife.limit.TimeLimitController
import kotlinx.coroutines.launch
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.viewModelFactory
import app.dailylife.AppContainer
import app.dailylife.DailyLifeApp
import app.dailylife.core.lock.NightLock
import app.dailylife.grow.GrowScreen
import app.dailylife.grow.GrowViewModel
import app.dailylife.grow.SkillScreen
import app.dailylife.learn.LearnHomeScreen
import app.dailylife.learn.LearnViewModel
import app.dailylife.learn.PathScreen
import app.dailylife.learn.LessonScreen
import app.dailylife.learn.QuizMode
import app.dailylife.learn.QuizScreen
import app.dailylife.learn.QuizViewModel
import app.dailylife.me.MeScreen
import app.dailylife.programme.FinishedScreen
import app.dailylife.programme.HistoryScreen
import app.dailylife.programme.ProgrammeScreen
import app.dailylife.programme.ProgrammeViewModel
import app.dailylife.programme.ProgrammesViewModel
import app.dailylife.programme.StartScreen
import app.dailylife.ui.theme.Spacing
import app.dailylife.me.MeViewModel
import app.dailylife.me.settings.DaysScreen
import app.dailylife.me.settings.HelpScreen
import app.dailylife.me.settings.LanguageScreen
import app.dailylife.me.settings.LockSettingsScreen
import app.dailylife.me.settings.PrayerSettingsScreen
import app.dailylife.reading.NightReadingScreen
import app.dailylife.reading.ReadingViewModel
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.alarm.Notifications
import app.dailylife.setup.MineFlow
import app.dailylife.setup.MineViewModel
import app.dailylife.setup.PlanMaker
import app.dailylife.setup.SetupFlow
import app.dailylife.setup.SetupViewModel
import app.dailylife.today.FullDayScreen
import app.dailylife.today.SystemChecks
import app.dailylife.today.TodayScreen
import app.dailylife.today.TodayViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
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
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.motion.Motion
import app.dailylife.ui.motion.MessageHostView
import app.dailylife.ui.motion.PillLayout
import app.dailylife.ui.motion.PillSelector
import app.dailylife.ui.motion.pillContentColor
import app.dailylife.ui.motion.rememberMessageHost
import app.dailylife.ui.theme.upwardShadow
import app.dailylife.ui.theme.Canvas
import app.dailylife.ui.theme.InkMuted
import app.dailylife.ui.theme.OnHero
import androidx.compose.ui.text.font.FontWeight
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Surface

object Routes {
    const val TODAY = "today"
    const val TODAY_FULL = "today/full"
    const val GROW = "grow"
    const val SKILL = "grow/skill/{id}"
    const val PROGRAMME_START = "grow/programme/start/{id}"
    const val PROGRAMME = "grow/programme/{runId}"
    const val PROGRAMME_FINISHED = "grow/programme/finished/{runId}"
    const val LEARN = "learn"
    const val LEARN_LESSON = "learn/lesson/{pathId}/{lessonId}"
    const val LEARN_QUIZ = "learn/quiz/{pathId}/{lessonId}"
    const val LEARN_REVIEW = "learn/review"
    const val LEARN_PATH = "learn/path/{pathId}"
    const val ME = "me"
    const val PROGRAMME_HISTORY = "me/programmes"
    const val READING = "reading"
    const val SETUP = "setup"
    const val SETTINGS_PRAYER = "settings/prayer"
    const val SETTINGS_DAYS = "settings/days"
    const val SETTINGS_LOCK = "settings/lock"
    const val SETTINGS_LANGUAGE = "settings/language"
    const val SETTINGS_MINE = "settings/mine"
    const val SETTINGS_HELP = "settings/help"
}

/** Screens that fill the whole display: no bottom bar. */
private val HiddenBar = setOf(
    Routes.SETUP, Routes.READING, Routes.PROGRAMME_FINISHED, Routes.LEARN_LESSON, Routes.LEARN_QUIZ, Routes.LEARN_REVIEW,
    Routes.SETTINGS_MINE,
)

private class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val Tabs = listOf(
    Tab(Routes.TODAY, R.string.tab_today, FeatherHome),
    Tab(Routes.GROW, R.string.tab_grow, FeatherTarget),
    Tab(Routes.LEARN, R.string.tab_learn, FeatherBookOpen),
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
        // Both libraries read and parse files the first time; wait for that off the main thread, never on it.
        withContext(Dispatchers.IO) { container.programmeLibrary; container.learnLibrary }
        handled = asked
        value = route
    }
    val first = start ?: return Box(Modifier.fillMaxSize().background(Canvas))
    // One for the whole app: Today cards, Grow, Me badges and the to-front finish check all share it.
    val programmes = programmesViewModel(container)
    val learn = learnViewModel(container)

    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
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
    }
    // A programme reminder opens that programme's page, whether the app was closed or already open.
    var programmeHandled by remember { mutableStateOf<RouteRequest?>(null) }
    LaunchedEffect(request, first) {
        if (request != null && request !== programmeHandled && request.route.startsWith(Notifications.PROGRAMME_ROUTE_PREFIX)) {
            programmeHandled = request
            withContext(Dispatchers.Main) { nav.navigate(request.route) { launchSingleTop = true } }
        }
    }
    // App to front: finish every run whose last day has passed (also when it was several days ago).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, programmes, learn) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) {
                programmes.refresh()
                learn.refreshDay()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    // Any finished run whose Finished screen has not been shown opens it, one at a time: the screen marks the run seen,
    // and the next one opens once the person leaves it. Setup, night reading and the run's own page are left alone.
    val pendingFinish by programmes.pendingFinish.collectAsState()
    LaunchedEffect(pendingFinish, current) {
        val id = pendingFinish ?: return@LaunchedEffect
        val skip = current == null || current == Routes.SETUP || current == Routes.READING || current == Routes.PROGRAMME_FINISHED ||
            (current == Routes.PROGRAMME && entry?.arguments?.getString("runId") == id)
        if (!skip) withContext(Dispatchers.Main) { nav.navigate("grow/programme/finished/$id") { launchSingleTop = true } }
    }
    val messages = rememberMessageHost()
    val motion = LocalMotion.current
    CompositionLocalProvider(LocalMessages provides messages) {
    Scaffold(
        containerColor = Canvas,
        snackbarHost = { MessageHostView(messages) },
        bottomBar = {
            if (current !in HiddenBar) BottomBar(current) { route ->
                // From Full day the Today tab just steps back to the dashboard.
                if (route == Routes.TODAY && current == Routes.TODAY_FULL) nav.popBackStack(Routes.TODAY, inclusive = false)
                else nav.navigate(route) {
                    // Today is always the base of the tab stack, whether or not setup came first.
                    popUpTo(Routes.TODAY) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
    ) { padding ->
        NavHost(
            nav, startDestination = first, modifier = Modifier.padding(padding),
            enterTransition = { if (isTabChange()) tabEnter(motion) else pageEnter(motion) },
            exitTransition = { if (isTabChange()) tabExit(motion) else pageCovered(motion) },
            popEnterTransition = { if (isTabChange()) tabEnter(motion) else pageUncovered(motion) },
            popExitTransition = { if (isTabChange()) tabExit(motion) else pageExit(motion) },
        ) {
            page(Routes.SETUP) {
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
                                maker = planMaker(container),
                            )
                        }
                    },
                )
                SetupFlow(vm) {
                    nav.navigate(Routes.TODAY) { popUpTo(Routes.SETUP) { inclusive = true } }
                }
            }
            page(Routes.TODAY) {
                val vm = todayViewModel(container)
                TodayScreen(
                    vm,
                    onSetCity = { nav.navigate(Routes.SETTINGS_PRAYER) },
                    onOpenPrayerSettings = { nav.navigate(Routes.SETTINGS_PRAYER) },
                    onOpenFullDay = { nav.navigate(Routes.TODAY_FULL) { launchSingleTop = true } },
                    programmes = programmes,
                    onOpenRun = { id -> nav.navigate("grow/programme/$id") },
                    learn = learn,
                    onOpenLesson = { pathId, lessonId -> nav.navigate("learn/lesson/$pathId/$lessonId") },
                )
            }
            page(Routes.TODAY_FULL) { backStack ->
                val context = LocalContext.current.applicationContext
                // The same view model as Today, so done marks and prayer answers are shared.
                val vm = todayViewModel(container, owner = remember(backStack) { nav.getBackStackEntry(Routes.TODAY) })
                val scope = rememberCoroutineScope()
                val controller = remember { TimeLimitController(context, container) }
                val activeLimit by container.settings.activeLimit.collectAsState(null)
                FullDayScreen(
                    vm,
                    onBack = { nav.popBackStack() },
                    onStartLimit = { block -> scope.launch { controller.start(block) } },
                    onStopLimit = { scope.launch { controller.stop() } },
                    activeLimit = activeLimit,
                )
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
            page(Routes.GROW) {
                val vm = growViewModel(container)
                GrowScreen(
                    vm,
                    programmes = programmes,
                    onOpenRun = { id -> nav.navigate("grow/programme/$id") },
                    onOpenStart = { id -> nav.navigate("grow/programme/start/$id") },
                    onOpenSkill = { id -> nav.navigate("grow/skill/$id") },
                )
            }
            page(Routes.PROGRAMME_START) { backStack ->
                val id = backStack.arguments?.getString("id").orEmpty()
                val programme = container.programmeLibrary.programme(id)
                if (programme == null) {
                    LaunchedEffect(id) { nav.popBackStack() }
                } else {
                    StartScreen(
                        programme, programmes, container.clock,
                        onBack = { nav.popBackStack() },
                        onOpenRun = { runId ->
                            nav.navigate("grow/programme/$runId") { popUpTo(Routes.PROGRAMME_START) { inclusive = true } }
                        },
                        onStarted = { nav.popBackStack() },
                    )
                }
            }
            page(Routes.PROGRAMME) { backStack ->
                val runId = backStack.arguments?.getString("runId").orEmpty()
                ProgrammeScreen(
                    programmeViewModel(container, runId),
                    onBack = { nav.popBackStack() },
                    onFinished = {
                        nav.navigate("grow/programme/finished/$runId") {
                            popUpTo(Routes.PROGRAMME) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            page(Routes.PROGRAMME_FINISHED) { backStack ->
                val runId = backStack.arguments?.getString("runId").orEmpty()
                FinishedScreen(
                    programmeViewModel(container, runId),
                    onBack = { nav.popBackStack() },
                    onOpenRun = { id ->
                        nav.navigate("grow/programme/$id") { popUpTo(Routes.PROGRAMME_FINISHED) { inclusive = true } }
                    },
                )
            }
            page(Routes.SKILL) { backStack ->
                val vm = growViewModel(container)
                SkillScreen(vm, backStack.arguments?.getString("id").orEmpty()) { nav.popBackStack() }
            }
            // "Back to Learn" lands on Learn when it is on the stack (a Path or Today start leaves it below), else just goes back.
            val closeQuiz: () -> Unit = { if (!nav.popBackStack(Routes.LEARN, inclusive = false)) nav.popBackStack() }
            page(Routes.LEARN) {
                LearnHomeScreen(
                    learn,
                    onOpenLesson = { pathId, lessonId -> nav.navigate("learn/lesson/$pathId/$lessonId") },
                    onOpenReview = { nav.navigate(Routes.LEARN_REVIEW) },
                    onOpenPath = { nav.navigate("learn/path/$it") },
                )
            }
            page(Routes.LEARN_PATH) { backStack ->
                PathScreen(
                    learn, backStack.arguments?.getString("pathId").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpenLesson = { pathId, lessonId -> nav.navigate("learn/lesson/$pathId/$lessonId") },
                )
            }
            page(Routes.LEARN_LESSON) { backStack ->
                val pathId = backStack.arguments?.getString("pathId").orEmpty()
                val lessonId = backStack.arguments?.getString("lessonId").orEmpty()
                val path = container.learnLibrary.path(pathId)
                val lesson = path?.lessons?.firstOrNull { it.id == lessonId }
                val progress by container.learn.progress.collectAsState(null)
                val done = progress
                if (path == null || lesson == null) {
                    LaunchedEffect(pathId, lessonId) { nav.popBackStack() }
                } else if (done != null) {
                    LessonScreen(
                        path, lesson,
                        readAgain = done[pathId]?.containsKey(lessonId) == true,
                        onClose = { nav.popBackStack() },
                        // The lesson leaves the stack, so Back from the quiz returns to Learn.
                        onStartQuiz = {
                            nav.navigate("learn/quiz/$pathId/$lessonId") { popUpTo(Routes.LEARN_LESSON) { inclusive = true } }
                        },
                    )
                }
            }
            page(Routes.LEARN_QUIZ) { backStack ->
                val pathId = backStack.arguments?.getString("pathId").orEmpty()
                val lessonId = backStack.arguments?.getString("lessonId").orEmpty()
                val path = container.learnLibrary.path(pathId)
                val vm = quizViewModel(container, learn, QuizMode.Lesson(pathId, lessonId))
                val home by learn.ui.collectAsState()
                val row = home?.let { h -> (h.started + h.notStarted + h.finished).firstOrNull { it.path.id == pathId } }
                // The saved count can lag the save by a moment, so the result never shows less than this lesson makes it.
                QuizScreen(vm, path, doneCount = maxOf(row?.done ?: 0, vm.doneAfter), onClose = closeQuiz)
            }
            page(Routes.LEARN_REVIEW) {
                val vm = quizViewModel(container, learn, QuizMode.Review)
                QuizScreen(vm, path = null, doneCount = 0, onClose = closeQuiz)
            }
            page(Routes.ME) {
                val learnBadges by learn.badges.collectAsState()
                MeScreen(meViewModel(container), onOpen = { nav.navigate(it) }, programmes = programmes, learnBadges = learnBadges)
            }
            page(Routes.PROGRAMME_HISTORY) {
                HistoryScreen(
                    programmes, onBack = { nav.popBackStack() },
                    onOpen = { runId, finished ->
                        nav.navigate(if (finished) "grow/programme/finished/$runId" else "grow/programme/$runId")
                    },
                )
            }
            page(Routes.SETTINGS_PRAYER) { PrayerSettingsScreen(meViewModel(container)) { nav.popBackStack() } }
            page(Routes.SETTINGS_DAYS) { DaysScreen(meViewModel(container)) { nav.popBackStack() } }
            page(Routes.SETTINGS_LOCK) { LockSettingsScreen(meViewModel(container)) { nav.popBackStack() } }
            page(Routes.SETTINGS_LANGUAGE) { LanguageScreen(meViewModel(container)) { nav.popBackStack() } }
            page(Routes.SETTINGS_MINE) {
                val context = LocalContext.current.applicationContext
                val vm = viewModel<MineViewModel>(
                    factory = viewModelFactory {
                        initializer { MineViewModel(planMaker(container)) { AlarmScheduler(context, container).rescheduleAll() } }
                    },
                )
                MineFlow(vm) { nav.popBackStack(Routes.SETTINGS_MINE, inclusive = true) }
            }
            page(Routes.SETTINGS_HELP) { HelpScreen { nav.popBackStack() } }
        }
    }
    }
}

private fun planMaker(c: AppContainer) = PlanMaker(c.settings, c.programmes, c.programmeLibrary, c.learnLibrary, c.learn, c.clock)

/** Screens that swap in place instead of sliding: the four tabs, and the two that hand over to Today. */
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

// Pages slide over from the end side (the left in Arabic) and back out the same way; the page below shifts a little.
private fun Move.pageEnter(m: MotionPrefs) = slideIntoContainer(SlideDirection.Start, tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageCovered(m: MotionPrefs) =
    slideOutOfContainer(SlideDirection.Start, tween(m.screen, easing = Motion.EaseOut)) { it / 5 } + fadeOut(tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageUncovered(m: MotionPrefs) =
    slideIntoContainer(SlideDirection.End, tween(m.screen, easing = Motion.EaseOut)) { it / 5 } + fadeIn(tween(m.screen, easing = Motion.EaseOut))

private fun Move.pageExit(m: MotionPrefs) = slideOutOfContainer(SlideDirection.End, tween(m.screen, easing = Motion.EaseOut))

/** A screen on the app's own background, so while pages slide the one below never shows through. */
private fun NavGraphBuilder.page(route: String, content: @Composable (NavBackStackEntry) -> Unit) =
    composable(route) { entry -> Box(Modifier.fillMaxSize().background(Canvas)) { content(entry) } }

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
private fun growViewModel(container: AppContainer): GrowViewModel = viewModel(
    factory = viewModelFactory {
        initializer {
            GrowViewModel(container.library, container.logs, container.settings, container.clock, container.challengeSession)
        }
    },
)

@Composable
private fun programmesViewModel(container: AppContainer): ProgrammesViewModel = viewModel(
    factory = viewModelFactory {
        initializer { ProgrammesViewModel(container.programmes, container.programmeLibrary, container.clock, container.photos) }
    },
)

@Composable
private fun learnViewModel(container: AppContainer): LearnViewModel = viewModel(
    factory = viewModelFactory {
        initializer { LearnViewModel(container.learnLibrary, container.learn, container.clock, container.settings.settings.map { it.pathPick }.distinctUntilChanged()) }
    },
)

/** One quiz per back stack entry; its answers live in the saved state, so a rotation resumes it. */
@Composable
private fun quizViewModel(container: AppContainer, learn: LearnViewModel, mode: QuizMode): QuizViewModel = viewModel(
    key = "quiz-$mode",
    factory = viewModelFactory {
        initializer { QuizViewModel(mode, learn, container.learnLibrary, container.clock, createSavedStateHandle()) }
    },
)

@Composable
private fun programmeViewModel(container: AppContainer, runId: String): ProgrammeViewModel = viewModel(
    key = "programme-$runId",
    factory = viewModelFactory {
        initializer { ProgrammeViewModel(runId, container.programmes, container.programmeLibrary, container.photos, container.clock) }
    },
)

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

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    val active = Tabs.firstOrNull { tab ->
        current?.startsWith(tab.route) == true || (tab.route == Routes.ME && current?.startsWith("settings/") == true)
    }
    Column(Modifier.fillMaxWidth().upwardShadow().background(Surface)) {
        // One black pill behind the selected tab's icon slides to the chosen one.
        PillSelector(
            options = Tabs, selected = active, onSelect = { onSelect(it.route) },
            pillColor = Ink, cornerRadius = 50.dp, role = Role.Tab,
            layout = PillLayout.Row, arrangement = Arrangement.SpaceAround,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            tag = { "tab_${it.route}" },
        ) { tab, selected ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.pillTarget().padding(horizontal = 24.dp, vertical = 4.dp)) {
                    Icon(tab.icon, contentDescription = null, tint = pillContentColor(selected, OnHero, InkMuted))
                }
                Text(
                    stringResource(tab.label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = pillContentColor(selected, Ink, InkMuted),
                    // Marks the selected tab for tests: "tab_<route>_selected" exists only on the chosen tab.
                    modifier = if (selected) Modifier.testTag("tab_${tab.route}_selected") else Modifier,
                )
            }
        }
    }
}
