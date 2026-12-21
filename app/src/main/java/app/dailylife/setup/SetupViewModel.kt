package app.dailylife.setup

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.prayer.PrayerSchedule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import app.dailylife.data.PlanRepository
import app.dailylife.data.SettingsStore
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SETUP_STEPS = 8

/** Where the "Make it mine" questions sit in setup. */
internal const val STEP_GOALS = 2
internal const val STEP_WEEK = 3
internal const val STEP_LEVEL = 4
internal const val STEP_NIGHT = 5
internal const val STEP_PERMISSIONS = 6
internal const val STEP_PLAN = 7

/** One prayer line of the location preview, with its time already formatted as HH:mm. */
data class PreviewTime(val slot: PrayerSlot, val time: String)

/**
 * State and actions of the first-run wizard. City, language and night save as soon as they are confirmed; the
 * "Make it mine" answers save together at the end.
 */
class SetupViewModel(
    private val finder: LocationFinder,
    loadApps: () -> List<AppEntry>,
    private val settings: SettingsStore,
    private val plan: PlanRepository,
    private val reschedule: suspend () -> Unit,
    private val clock: Clock,
    val maker: PlanMaker,
) : ViewModel() {
    /** 0-based: 0 language, 1 location, then the STEP_ constants. */
    var step by mutableIntStateOf(0); private set

    /** Null until the user picks one; the screen then shows the language the app is already using. */
    var lang by mutableStateOf<Lang?>(null); private set

    var locating by mutableStateOf(false); private set
    var showSearch by mutableStateOf(false); private set
    var searching by mutableStateOf(false); private set
    var notFound by mutableStateOf(false); private set
    var query by mutableStateOf(""); private set
    var place by mutableStateOf<Place?>(null); private set
    var preview by mutableStateOf<List<PreviewTime>>(emptyList()); private set

    var bedtime by mutableStateOf(NightLockSettings().bedtime); private set
    var wake by mutableStateOf(NightLockSettings().wake); private set
    var apps by mutableStateOf<List<AppEntry>>(emptyList()); private set
    var appsLoading by mutableStateOf(true); private set
    var selected by mutableStateOf<Set<String>>(emptySet()); private set

    var finishing by mutableStateOf(false); private set

    private var locateStarted = false
    private var locateJob: Job? = null
    private var searchJob: Job? = null

    init {
        viewModelScope.launch { maker.load() }
        viewModelScope.launch {
            val list = try {
                withContext(Dispatchers.IO) { loadApps() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not list apps", e)
                emptyList()
            }
            val defaults = NightLockSettings().lockedPackages
            apps = list
            appsLoading = false
            selected = list.map { it.pkg }.filter { it in defaults }.toSet()
        }
    }

    fun chooseLanguage(l: Lang) {
        lang = l
        viewModelScope.launch { settings.update { it.copy(lang = l) } }
    }

    fun back() {
        if (step > 0) step--
    }

    fun toLocation() {
        step = 1
    }

    /** Called when the location step opens. [granted] is whether coarse location is already allowed. */
    fun startLocating(granted: Boolean) {
        if (locateStarted) return
        locateStarted = true
        if (!granted) {
            showSearch = true
            return
        }
        locateJob = viewModelScope.launch {
            locating = true
            val found = try {
                finder.current()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Location failed", e)
                null
            }
            locating = false
            if (found == null) showSearch = true else showPlace(found)
        }
    }

    /** The user said no to the location permission, or chose to type instead. */
    fun typeCity() {
        locateStarted = true
        // A late GPS answer or a stuck search must not undo what the user types.
        locateJob?.cancel()
        searchJob?.cancel()
        locating = false
        searching = false
        showSearch = true
        place = null
        preview = emptyList()
        notFound = false
    }

    fun onQuery(text: String) {
        query = text
    }

    fun search() {
        val text = query.trim()
        if (text.isEmpty() || searching) return
        locateJob?.cancel()
        locating = false
        searchJob = viewModelScope.launch {
            searching = true
            notFound = false
            val found = try {
                finder.search(text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "City search failed", e)
                null
            }
            searching = false
            if (found == null) {
                place = null
                preview = emptyList()
                notFound = true
            } else {
                showPlace(found)
            }
        }
    }

    private fun showPlace(p: Place) {
        place = p
        notFound = false
        val date = LocalDate.now(clock.withZone(p.zone))
        val d = PrayerSchedule.day(date, p.coordinates, p.zone)
        val format = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        preview = PrayerSlot.entries.map { PreviewTime(it, d[it].start.format(format)) }
    }

    fun confirmPlace() {
        val p = place ?: return
        viewModelScope.launch { settings.update { it.copy(place = p) } }
        step = STEP_GOALS
    }

    /** From one "Make it mine" question to the next, and on to the night step. */
    fun next() {
        if (step in STEP_GOALS..STEP_LEVEL) step++
    }

    fun toPlan() {
        step = STEP_PLAN
    }

    fun pickBedtime(t: LocalTime) {
        bedtime = t
    }

    fun pickWake(t: LocalTime) {
        wake = t
    }

    fun toggleApp(pkg: String, on: Boolean) {
        selected = if (on) selected + pkg else selected - pkg
    }

    fun confirmNight() {
        val lock = NightLockSettings(bedtime = bedtime, wake = wake, lockedPackages = selected, enabled = true)
        viewModelScope.launch { settings.update { it.copy(lock = lock) } }
        maker.shownLock = lock
        step = STEP_PERMISSIONS
    }

    /**
     * Saves the answers ([start]: and starts the plan), plants the starter days, sets the alarms, marks setup done,
     * then hands over to the app. If the programme cannot start, setup stays on the plan and says so.
     */
    fun finish(start: Boolean, onDone: () -> Unit) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            if (!maker.save(start)) {
                finishing = false
                return@launch
            }
            plan.seedIfEmpty()
            try {
                reschedule()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The app re-plans alarms at every start; do not trap the user in setup over it.
                Log.e(TAG, "Scheduling alarms after setup failed", e)
            }
            settings.update { it.copy(setupDone = true) }
            onDone()
        }
    }

    private companion object {
        const val TAG = "SetupViewModel"
    }
}
