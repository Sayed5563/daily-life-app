package app.dailylife.me

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.lock.NightLock
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSource
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.core.stats.Habit
import app.dailylife.core.things.GamingBudget
import app.dailylife.core.stats.Stats
import app.dailylife.core.stats.WeekStats
import app.dailylife.data.LogRepository
import app.dailylife.data.PlanRepository
import app.dailylife.data.SettingsStore
import app.dailylife.setup.AppEntry
import app.dailylife.setup.LocationFinder
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The reminder choices, in minutes before a prayer; 0 means off. */
val ReminderOptions = listOf(0, 5, 10, 15, 20, 30)

/** One prayer line on the prayer settings screen: today's start time (nudge included) and the current nudge. */
data class SlotLine(val slot: PrayerSlot, val time: String, val nudge: Int)

data class MeUi(
    val today: LocalDate,
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val week: WeekStats,
    /** Prayers on time last week, from its start to the weekday matching today (like for like); null when none were on time. */
    val prayersOnTimeLastWeek: Int? = null,
    val habit: Habit,
    val month: YearMonth,
    val isCurrentMonth: Boolean,
    /** Heat level 0..3 for every day of [month]. */
    val cells: Map<LocalDate, Int>,
    val streaks: Map<Habit, Int>,
    val settings: AppSettings,
    val times: List<SlotLine>,
    /** Where today's [times] came from; null when no city is set. */
    val timesSource: PrayerSource? = null,
    /** Inside the night-lock window: the wake time after which the lock may be weakened again; else null. */
    val lockGuardedUntil: LocalTime? = null,
)

/** State and actions for the Me tab and its five settings screens. Every setting is saved as soon as it changes. */
@OptIn(ExperimentalCoroutinesApi::class)
class MeViewModel(
    private val settings: SettingsStore,
    logs: LogRepository,
    private val plan: PlanRepository,
    private val finder: LocationFinder,
    private val loadApps: () -> List<AppEntry>,
    private val reschedule: suspend () -> Unit,
    private val clock: Clock,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    /** Keeps a copy of a picked recording and returns its name; null when it is not a sound. */
    private val importAdhan: suspend (Uri) -> String? = { null },
) : ViewModel() {
    private val habit = MutableStateFlow(Habit.PRAYERS)
    private val templateLock = Mutex()
    private val month = MutableStateFlow(YearMonth.now(clock))

    val ui: StateFlow<MeUi?> = combine(settings.settings.map { it.copy(lang = Lang.EN) }.distinctUntilChanged(), habit, month) { s, h, m -> Triple(s, h, m) }
        .flatMapLatest { (s, h, m) ->
            val zone = s.place?.zone ?: clock.zone
            val today = LocalDate.now(clock.withZone(zone))
            // A year back is enough for any streak that still matters; the shown month may reach further.
            val from = minOf(m.atDay(1), today.minusDays(366))
            val to = maxOf(today, m.atEndOfMonth())
            logs.logs(from, to).map { l ->
                val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                MeUi(
                    today = today,
                    weekStart = weekStart,
                    weekEnd = weekStart.plusDays(6),
                    week = Stats.week(weekStart, l, zone),
                    prayersOnTimeLastWeek = l.prayers.count { it.onTime && it.date >= weekStart.minusWeeks(1) && it.date <= today.minusWeeks(1) }.takeIf { it > 0 },
                    habit = h,
                    month = m,
                    isCurrentMonth = m >= YearMonth.from(today),
                    cells = Stats.month(h, m, l),
                    streaks = Habit.entries.associateWith { Stats.streak(it, today, l) },
                    settings = s,
                    times = timesFor(s, today),
                    timesSource = s.place?.let { PrayerSchedule.day(today, it.coordinates, it.zone, s.nudges, s.highLat).source },
                    lockGuardedUntil = s.lock.wake.takeIf { NightLock.changesGuarded(placeNow(s), s.lock) },
                )
            }
        }
        // The language is applied last: a switch only re-labels what is already there.
        .combine(settings.settings.map { it.lang }.distinctUntilChanged()) { u, lang -> u.copy(settings = u.settings.copy(lang = lang)) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val templates: StateFlow<Map<DayTemplate, List<Block>>> = plan.templateBlocks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DayTemplate.entries.associateWith { emptyList() })

    /** Phone apps that can be locked; loaded the first time the night-lock or gaming screen asks. */
    var apps by mutableStateOf<List<AppEntry>>(emptyList()); private set

    /** Until the list has arrived the screen shows placeholder rows, never "no apps". */
    var appsLoading by mutableStateOf(true); private set
    private var appsLoaded = false

    var locating by mutableStateOf(false); private set
    var searching by mutableStateOf(false); private set
    var showSearch by mutableStateOf(false); private set
    var gpsFailed by mutableStateOf(false); private set
    var notFound by mutableStateOf(false); private set
    var query by mutableStateOf(""); private set

    private fun timesFor(s: AppSettings, today: LocalDate): List<SlotLine> {
        val place = s.place ?: return emptyList()
        val day = PrayerSchedule.day(today, place.coordinates, place.zone, s.nudges, s.highLat)
        val format = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        return PrayerSlot.entries.map { SlotLine(it, day[it].start.format(format), s.nudges[it] ?: 0) }
    }

    // ── Heat map ───────────────────────────────────────────────────────────────────────────────

    fun chooseHabit(h: Habit) { habit.value = h }

    fun previousMonth() { month.value = month.value.minusMonths(1) }

    /** Stops at the current month: there is nothing to show in the future. */
    fun nextMonth() {
        if (ui.value?.isCurrentMonth == false) month.value = month.value.plusMonths(1)
    }

    // ── Prayer times and city ──────────────────────────────────────────────────────────────────

    fun nudge(slot: PrayerSlot, delta: Int) = saveAndReschedule {
        it.copy(nudges = it.nudges + (slot to PrayerSchedule.clampNudge((it.nudges[slot] ?: 0) + delta)))
    }

    fun setReminder(minutes: Int) {
        if (minutes !in ReminderOptions) return
        saveAndReschedule { it.copy(reminderMinutes = minutes) }
    }

    fun changeGaming(minutes: Int) {
        viewModelScope.launch { settings.update { it.copy(gamingMinutes = (it.gamingMinutes + minutes).coerceIn(GamingBudget.Range)) } }
    }

    fun setGamingClosed(on: Boolean) {
        viewModelScope.launch { settings.update { it.copy(gamingClosed = on) } }
    }

    fun toggleGamingApp(pkg: String, on: Boolean) {
        viewModelScope.launch { settings.update { it.copy(gamingApps = if (on) it.gamingApps + pkg else it.gamingApps - pkg) } }
    }

    fun setGamingWaits(on: Boolean) {
        viewModelScope.launch { settings.update { it.copy(gamingWaits = on) } }
    }

    var adhanLoading by mutableStateOf(false); private set
    var adhanFailed by mutableStateOf(false); private set

    /** The first recording turns the adhan on for every prayer; a later one keeps what was chosen. */
    fun pickAdhan(uri: Uri) {
        if (adhanLoading) return
        adhanLoading = true
        adhanFailed = false
        viewModelScope.launch {
            val name = guarded("Could not take the recording") { importAdhan(uri) }
            if (name == null) {
                adhanFailed = true
            } else {
                settings.update { s ->
                    s.copy(adhanName = name, adhanSlots = if (s.adhanName == null) PrayerSlot.entries.toSet() else s.adhanSlots)
                }
            }
            adhanLoading = false
        }
    }

    fun setAdhan(slot: PrayerSlot, on: Boolean) {
        viewModelScope.launch { settings.update { it.copy(adhanSlots = if (on) it.adhanSlots + slot else it.adhanSlots - slot) } }
    }

    fun useGps() {
        gpsFailed = false
        notFound = false
        locating = true
        viewModelScope.launch {
            val found = guarded("Location failed") { finder.current() }
            locating = false
            if (found == null) {
                gpsFailed = true
                showSearch = true
            } else {
                setPlace(found)
            }
        }
    }

    /** The location permission was refused: go straight to typing. */
    fun gpsDenied() {
        gpsFailed = true
        showSearch = true
    }

    fun typeCity() {
        showSearch = true
        gpsFailed = false
    }

    fun onQuery(text: String) { query = text }

    fun search() {
        val text = query.trim()
        if (text.isEmpty() || searching) return
        viewModelScope.launch {
            searching = true
            notFound = false
            val found = guarded("City search failed") { finder.search(text) }
            searching = false
            if (found == null) notFound = true else setPlace(found)
        }
    }

    private suspend fun setPlace(p: Place) {
        showSearch = false
        gpsFailed = false
        notFound = false
        query = ""
        saveNow { it.copy(place = p) }
        // The city has been checked: the time-zone notice has done its job.
        settings.setZoneChangedNotice(false)
    }

    private suspend fun <T> guarded(what: String, block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, what, e)
        null
    }

    // ── My days ────────────────────────────────────────────────────────────────────────────────

    fun setDayTemplate(day: DayOfWeek, t: DayTemplate) = saveAndReschedule { it.copy(week = it.week + (day to t)) }

    /** Adds [block] (new id) or replaces the block with the same id. */
    fun saveBlock(t: DayTemplate, block: Block) = editTemplate(t) { current ->
        if (block.id.isNotBlank() && current.any { it.id == block.id }) {
            current.map { if (it.id == block.id) block else it }
        } else {
            current + block.copy(id = newId())
        }
    }

    fun deleteBlock(t: DayTemplate, id: String) = editTemplate(t) { current -> current.filter { it.id != id } }

    /** Undo of [deleteBlock]: puts [block] back with its own id at [index] (or last if the list is now shorter). */
    suspend fun restoreBlock(t: DayTemplate, block: Block, index: Int) {
        templateLock.withLock {
            val current = plan.templateBlocks().first()[t].orEmpty()
            if (current.none { it.id == block.id }) {
                plan.saveTemplate(t, current.toMutableList().also { it.add(index.coerceIn(0, it.size), block) })
            }
        }
        rescheduleSafely()
    }

    /** Read-modify-write of one template, one edit at a time, from what is stored (not a possibly stale screen copy). */
    private fun editTemplate(t: DayTemplate, f: (List<Block>) -> List<Block>) {
        viewModelScope.launch {
            templateLock.withLock {
                val current = plan.templateBlocks().first()[t].orEmpty()
                plan.saveTemplate(t, f(current))
            }
            rescheduleSafely()
        }
    }

    // ── Night lock ─────────────────────────────────────────────────────────────────────────────

    fun loadAppsOnce() {
        if (appsLoaded) return
        appsLoaded = true
        viewModelScope.launch {
            apps = guarded("Could not list apps") { withContext(Dispatchers.IO) { loadApps() } } ?: emptyList()
            appsLoading = false
        }
    }

    fun setLockEnabled(on: Boolean) = saveLock { it.copy(enabled = on) }

    fun setBedtime(t: LocalTime) = saveLock { it.copy(bedtime = t) }

    fun setWake(t: LocalTime) = saveLock { it.copy(wake = t) }

    fun toggleApp(pkg: String, on: Boolean) = saveLock {
        it.copy(lockedPackages = if (on) it.lockedPackages + pkg else it.lockedPackages - pkg)
    }

    /** Saves a night-lock change, unless it is inside the lock window and would weaken the lock (R23). */
    private fun saveLock(f: (NightLockSettings) -> NightLockSettings) {
        viewModelScope.launch {
            var applied = false
            settings.update { cur ->
                val next = f(cur.lock)
                if (NightLock.changesGuarded(placeNow(cur), cur.lock) && NightLock.weakens(cur.lock, next)) {
                    cur
                } else {
                    applied = true
                    cur.copy(lock = next)
                }
            }
            if (applied) rescheduleSafely()
        }
    }

    private fun placeNow(s: AppSettings): ZonedDateTime = ZonedDateTime.now(clock.withZone(s.place?.zone ?: clock.zone))

    // ── Language ───────────────────────────────────────────────────────────────────────────────

    fun setLanguage(l: Lang) { viewModelScope.launch { settings.update { it.copy(lang = l) } } }

    // ── Saving ─────────────────────────────────────────────────────────────────────────────────

    private fun saveAndReschedule(f: (AppSettings) -> AppSettings) {
        viewModelScope.launch { saveNow(f) }
    }

    private suspend fun saveNow(f: (AppSettings) -> AppSettings) {
        settings.update(f)
        rescheduleSafely()
    }

    private suspend fun rescheduleSafely() {
        try {
            reschedule()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The app re-plans alarms at every start; a failure here must not lose the saved setting.
            Log.e(TAG, "Re-planning alarms failed", e)
        }
    }

    private companion object {
        const val TAG = "MeViewModel"
    }
}
