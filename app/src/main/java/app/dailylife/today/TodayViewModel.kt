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
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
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
    val hasOverride: Boolean,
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

    /** Depends only on the lock setting and [recheck]; the system calls run off the main thread. */
    private fun warningsFlow(lockEnabled: Boolean): Flow<List<Warning>> = recheck.map {
        val lockOn = checks.lockServiceOn()
        when {
            lockEnabled && !lockOn -> listOf(Warning.LOCK_OFF)
            !checks.notificationsOn() || !lockOn || !checks.batteryOk() -> listOf(Warning.PERMISSIONS_MISSING)
            else -> emptyList()
        }
    }.flowOn(Dispatchers.Default)

    /** Everything that only changes when the plan, the logs or the date change; not per tick. */
    private class DayData(
        val place: Place,
        val date: LocalDate,
        val lang: Lang,
        val bedtime: LocalTime,
        val template: DayTemplate?,
        val blocks: List<Block>,
        val hasOverride: Boolean,
        val items: List<TimelineItem>,
        val done: Set<String>,
        val prayed: Map<PrayerSlot, Boolean>,
        val challenge: ChallengeIdea,
        val challengeDone: Boolean,
        val started: Boolean,
        val prayers: PrayerDay,
        val tomorrow: PrayerDay,
    )

    private var lastDate: LocalDate? = null

    val state: StateFlow<TodayState?> = settings.settings.flatMapLatest { s ->
        val place = s.place ?: return@flatMapLatest flowOf(TodayState.NoPlace)
        val zone = place.zone
        instant.map { ZonedDateTime.ofInstant(it, zone).toLocalDate() }.distinctUntilChanged().flatMapLatest { date ->
            // A new day starts clean; a restart of this flow on the same day keeps the state.
            if (lastDate != null && lastDate != date) {
                skip.value = 0
                started.value = false
                _askPrayer.value = null
            }
            lastDate = date
            val today = PrayerSchedule.day(date, place.coordinates, zone, s.nudges, s.highLat)
            val tomorrow = PrayerSchedule.day(date.plusDays(1), place.coordinates, zone, s.nudges, s.highLat)
            val plans = combine(plan.templateBlocks(), plan.overrides(date, date), plan.doneBlockIds(date)) { t, o, d ->
                Triple(t, o, d)
            }
            val extras = combine(logs.logs(date.minusDays(RECENT_DAYS), date), skip, started) { l, k, st -> Triple(l, k, st) }
            val data = combine(plans, extras) { (templates, overrides, done), (log, skipped, isStarted) ->
                val blocks = DayPlanner.blocksFor(date, s.week, templates, overrides)
                val recent = log.challenges.filter { it.done && it.date != date }.mapNotNull { it.ideaId }.toSet()
                DayData(
                    place = place, date = date, lang = s.lang, bedtime = s.lock.bedtime, template = s.week[date.dayOfWeek],
                    blocks = blocks, hasOverride = overrides.containsKey(date),
                    items = DayPlanner.timeline(blocks, today, zone, s.lock.bedtime),
                    done = done,
                    prayed = log.prayers.filter { it.date == date }.associate { it.slot to it.onTime },
                    challenge = ChallengePicker.forDate(date, recent, skipped),
                    challengeDone = log.challenges.any { it.date == date && it.done },
                    started = isStarted, prayers = today, tomorrow = tomorrow,
                )
            }
            combine(data, instant, warningsFlow(s.lock.enabled)) { d, inst, warnings ->
                TodayState.Ready(compose(d, ZonedDateTime.ofInstant(inst, zone), warnings))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The only per-tick work: now, the next prayer and the progress bar. */
    private fun compose(d: DayData, now: ZonedDateTime, warnings: List<Warning>): TodayUi {
        val next = PrayerSchedule.next(now, d.prayers, d.tomorrow)
        val previousStart = d.prayers.slots.map { it.start }.lastOrNull { !it.isAfter(now) } ?: d.date.atStartOfDay(now.zone)
        val span = Duration.between(previousStart, next.at).toMillis().coerceAtLeast(1)
        val progress = (Duration.between(previousStart, now).toMillis().toFloat() / span).coerceIn(0f, 1f)
        return TodayUi(
            next = next, placeName = d.place.name, items = d.items, done = d.done, prayed = d.prayed,
            challenge = d.challenge, challengeDone = d.challengeDone, now = now, bedtime = d.bedtime, warnings = warnings,
            date = d.date, lang = d.lang, template = d.template, blocks = d.blocks, challengeStarted = d.started,
            progress = progress, prayers = d.prayers, hasOverride = d.hasOverride,
        )
    }

    private val ui: TodayUi? get() = (state.value as? TodayState.Ready)?.ui

    fun onPrayerTap(slot: PrayerSlot) {
        val u = ui ?: return
        val s = u.prayers[slot]
        when {
            u.now.isBefore(s.start) -> Unit // not started yet: nothing to mark
            PrayerSchedule.isWithinSlot(s, u.now) -> mark(u.date, slot, true)
            else -> _askPrayer.value = slot
        }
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
                    // Today has its own list, so the template change would not show here without this.
                    if (u.hasOverride) plan.saveOverride(u.date, u.blocks + added)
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
