package app.dailylife.today

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.grow.ChallengeIdea
import app.dailylife.core.grow.ChallengePicker
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayPlanner
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.TimelineItem
import app.dailylife.core.prayer.NextPrayer
import app.dailylife.core.prayer.PrayerDay
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.PrayerMark
import app.dailylife.data.LogRepository
import app.dailylife.data.PlanRepository
import app.dailylife.data.SettingsStore
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.setup.batteryAllowed
import app.dailylife.setup.notificationsGranted
import app.dailylife.ui.setAppLanguage
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Warning { LOCK_OFF, PERMISSIONS_MISSING }

data class TodayUi(
    val next: NextPrayer,
    val placeName: String,
    val items: List<TimelineItem>,
    val done: Set<String>,
    val prayed: Map<PrayerSlot, Boolean>,
    val challenge: ChallengeIdea?,
    val challengeDone: Boolean,
    val now: ZonedDateTime,
    val bedtime: LocalTime,
    val warnings: List<Warning>,
    // Not in the plan's list, but the screen needs them.
    val date: LocalDate,
    val lang: Lang,
    val template: DayTemplate?,
    val blocks: List<Block>,
    val challengeStarted: Boolean,
    /** 0..1 of the way from the previous prayer to the next. */
    val progress: Float,
    val prayers: PrayerDay,
)

sealed interface TodayState {
    data object NoPlace : TodayState
    data class Ready(val ui: TodayUi) : TodayState
}

/** What the phone currently allows; tests pass fakes. */
class SystemChecks(
    val lockServiceOn: () -> Boolean,
    val notificationsOn: () -> Boolean,
    val batteryOk: () -> Boolean,
) {
    companion object {
        fun android(context: Context): SystemChecks {
            val c = context.applicationContext
            return SystemChecks({ isLockServiceEnabled(c) }, { notificationsGranted(c) }, { batteryAllowed(c) })
        }
    }
}

enum class SaveScope { ONLY_TODAY, EVERY_TEMPLATE_DAY }

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(
    private val settings: SettingsStore,
    private val plan: PlanRepository,
    private val logs: LogRepository,
    private val clock: Clock,
    private val checks: SystemChecks,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val instant = MutableStateFlow(clock.instant())
    private val skip = MutableStateFlow(0)
    private val started = MutableStateFlow(false)
    private val recheck = MutableStateFlow(0)
    private val _askPrayer = MutableStateFlow<PrayerSlot?>(null)

    /** The prayer waiting for "Did you pray it on time?", if any. */
    val askPrayer: StateFlow<PrayerSlot?> = _askPrayer

    /** Called every second while the screen is visible. */
    fun tick() { instant.value = clock.instant() }

    /** Called when the app comes back to the front: settings may have changed. */
    fun recheckWarnings() { recheck.value += 1; tick() }

    val state: StateFlow<TodayState?> = settings.settings.flatMapLatest { s ->
        val place = s.place ?: return@flatMapLatest kotlinx.coroutines.flow.flowOf(TodayState.NoPlace)
        val zone = place.zone
        instant.map { ZonedDateTime.ofInstant(it, zone).toLocalDate() }.distinctUntilChanged().flatMapLatest { date ->
            val plans = combine(plan.templateBlocks(), plan.overrides(date, date), plan.doneBlockIds(date)) { t, o, d ->
                Triple(t, o, d)
            }
            val extras = combine(logs.logs(date.minusDays(RECENT_DAYS), date), skip, started, recheck) { l, k, st, _ ->
                Triple(l, k, st)
            }
            combine(plans, extras, instant) { (templates, overrides, done), (log, skipped, isStarted), inst ->
                TodayState.Ready(build(s, place, date, ZonedDateTime.ofInstant(inst, zone), templates, overrides, done, log, skipped, isStarted))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun build(
        s: AppSettings,
        place: Place,
        date: LocalDate,
        now: ZonedDateTime,
        templates: Map<DayTemplate, List<Block>>,
        overrides: Map<LocalDate, List<Block>>,
        done: Set<String>,
        log: app.dailylife.core.stats.Logs,
        skipped: Int,
        isStarted: Boolean,
    ): TodayUi {
        val zone = place.zone
        val blocks = DayPlanner.blocksFor(date, s.week, templates, overrides)
        val today = PrayerSchedule.day(date, place.coordinates, zone, s.nudges, s.highLat)
        val tomorrow = PrayerSchedule.day(date.plusDays(1), place.coordinates, zone, s.nudges, s.highLat)
        val next = PrayerSchedule.next(now, today, tomorrow)
        val previousStart = today.slots.map { it.start }.lastOrNull { !it.isAfter(now) } ?: date.atStartOfDay(zone)
        val span = java.time.Duration.between(previousStart, next.at).toMillis().coerceAtLeast(1)
        val progress = (java.time.Duration.between(previousStart, now).toMillis().toFloat() / span).coerceIn(0f, 1f)

        val todaysEntry = log.challenges.firstOrNull { it.date == date }
        val recent = log.challenges.filter { it.done && it.date != date }.mapNotNull { it.ideaId }.toSet()
        val idea = ChallengePicker.forDate(date, recent, skipped)

        val lockOff = s.lock.enabled && !checks.lockServiceOn()
        val permsMissing = !checks.notificationsOn() || !checks.lockServiceOn() || !checks.batteryOk()
        val warnings = when {
            lockOff -> listOf(Warning.LOCK_OFF)
            permsMissing -> listOf(Warning.PERMISSIONS_MISSING)
            else -> emptyList()
        }
        return TodayUi(
            next = next,
            placeName = place.name,
            items = DayPlanner.timeline(blocks, today, zone, s.lock.bedtime),
            done = done,
            prayed = log.prayers.filter { it.date == date }.associate { it.slot to it.onTime },
            challenge = idea,
            challengeDone = todaysEntry?.done == true,
            now = now,
            bedtime = s.lock.bedtime,
            warnings = warnings,
            date = date,
            lang = s.lang,
            template = s.week[date.dayOfWeek],
            blocks = blocks,
            challengeStarted = isStarted,
            progress = progress,
            prayers = today,
        )
    }

    private val ui: TodayUi? get() = (state.value as? TodayState.Ready)?.ui

    fun onPrayerTap(slot: PrayerSlot) {
        val u = ui ?: return
        if (PrayerSchedule.isWithinSlot(u.prayers[slot], u.now)) mark(u.date, slot, true) else _askPrayer.value = slot
    }

    fun answerPrayer(onTime: Boolean) {
        val slot = _askPrayer.value ?: return
        val date = ui?.date ?: return
        _askPrayer.value = null
        mark(date, slot, onTime)
    }

    fun dismissPrayerQuestion() { _askPrayer.value = null }

    private fun mark(date: LocalDate, slot: PrayerSlot, onTime: Boolean) {
        viewModelScope.launch { logs.markPrayer(PrayerMark(date, slot, onTime)) }
    }

    fun toggleDone(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.setBlockDone(u.date, block.id, block.id !in u.done) }
    }

    fun removeToday(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.saveOverride(u.date, u.blocks.filterNot { it.id == block.id }) }
    }

    fun editToday(block: Block) {
        val u = ui ?: return
        viewModelScope.launch { plan.saveOverride(u.date, u.blocks.map { if (it.id == block.id) block else it }) }
    }

    /** [block] needs no id: a fresh one is made here. */
    fun addBlock(block: Block, scope: SaveScope) {
        val u = ui ?: return
        val added = block.copy(id = newId())
        viewModelScope.launch {
            when (scope) {
                SaveScope.ONLY_TODAY -> plan.saveOverride(u.date, u.blocks + added)
                SaveScope.EVERY_TEMPLATE_DAY -> {
                    val template = u.template ?: return@launch
                    val current = plan.templateBlocks().first().getValue(template)
                    plan.saveTemplate(template, current + added)
                }
            }
        }
    }

    fun anotherIdea() { skip.value += 1 }

    fun startChallenge() { started.value = true }

    fun finishChallenge() {
        val u = ui ?: return
        val idea = u.challenge ?: return
        viewModelScope.launch {
            logs.saveChallenge(
                ChallengeEntry(u.date, idea.id, null, if (u.lang == Lang.AR) idea.ar else idea.en, done = true),
            )
        }
    }

    fun setLanguage(lang: Lang) {
        viewModelScope.launch { settings.update { it.copy(lang = lang) } }
        setAppLanguage(lang)
    }

    private companion object {
        const val RECENT_DAYS = 30L
    }
}
