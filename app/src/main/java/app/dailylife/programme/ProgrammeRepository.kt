package app.dailylife.programme

import androidx.room.withTransaction
import app.dailylife.core.programme.Level
import app.dailylife.core.programme.Programme
import app.dailylife.core.programme.ProgrammeRules
import app.dailylife.core.programme.StartCheck
import app.dailylife.data.AppDatabase
import app.dailylife.data.ProgrammeDayEntity
import app.dailylife.data.ProgrammeRunEntity
import android.util.Log
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

enum class RunState { ACTIVE, FINISHED, STOPPED }

data class RunDay(val day: Int, val date: LocalDate, val done: Boolean, val note: String?, val photo: String?)

/** [programme] is the snapshot taken when the run started; library updates never change it. */
data class Run(
    val id: String,
    val programme: Programme,
    val level: Level,
    val start: LocalDate,
    val reminder: LocalTime?,
    val state: RunState,
    val stoppedDay: Int?,
    val finishSeen: Boolean,
    val days: Map<Int, RunDay>,
)

/** Why [ProgrammeRepository.start] refused. */
class StartRefused(val check: StartCheck) : Exception("Cannot start programme: $check")

/**
 * Runs are never deleted. Every function that changes a run lives here, so a hook
 * (for example rescheduling reminders) has one place to attach to.
 */
open class ProgrammeRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    private val newId: () -> String,
) {
    private val dao = db.programmeDao()

    /** Called after start, stop, setDone, setReminder and finishDue change something (for example, to re-plan reminders). */
    var onChanged: suspend () -> Unit = {}

    private suspend fun changed() {
        try {
            onChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("ProgrammeRepository", "Change hook failed", e)
        }
    }

    private fun now(): ZonedDateTime = ZonedDateTime.now(clock)
    private fun today(): LocalDate = ProgrammeRules.programmeDate(now())

    fun runs(): Flow<List<Run>> = combine(dao.runs(), dao.days()) { runs, days ->
        val byRun = days.groupBy { it.runId }
        runs.mapNotNull { r -> toRun(r, byRun[r.id].orEmpty()) }
    }

    fun active(): Flow<List<Run>> = runs().map { list -> list.filter { it.state == RunState.ACTIVE } }

    open suspend fun start(p: Programme, level: Level, startsToday: Boolean, reminder: LocalTime?): Result<Run> {
        val result = startInTransaction(p, level, startsToday, reminder)
        if (result.isSuccess) changed()
        return result
    }

    private suspend fun startInTransaction(p: Programme, level: Level, startsToday: Boolean, reminder: LocalTime?): Result<Run> =
        db.withTransaction {
            val check = ProgrammeRules.canStart(p.id, dao.activeRuns().map { it.programmeId })
            if (check != StartCheck.OK) return@withTransaction Result.failure(StartRefused(check))
            val today = today()
            val start = if (startsToday) today else today.plusDays(1)
            val entity = ProgrammeRunEntity(
                id = newId(),
                programmeId = p.id,
                level = level.name,
                startDate = start.toEpochDay(),
                reminderMinutes = reminder?.let { it.hour * 60 + it.minute },
                state = RunState.ACTIVE.name,
                stoppedDay = null,
                finishSeen = false,
                snapshotJson = ContentJson.encodeProgramme(p),
                createdAt = clock.millis(),
            )
            dao.insertRun(entity)
            val days = (1..p.days).map {
                ProgrammeDayEntity(entity.id, it, start.plusDays((it - 1).toLong()).toEpochDay(), false, null, null)
            }
            days.forEach { dao.upsertDay(it) }
            Result.success(toRun(entity, days) ?: error("snapshot does not round-trip"))
        }

    /** Only the current programme day of an active run can change. */
    suspend fun setDone(runId: String, done: Boolean) {
        onCurrentDay(runId) { it.copy(done = done) }
        changed()
    }

    suspend fun saveNote(runId: String, note: String?, photo: String?) =
        onCurrentDay(runId) { it.copy(note = note, photo = photo) }

    suspend fun stop(runId: String) {
        db.withTransaction {
            val run = dao.run(runId) ?: return@withTransaction
            if (run.state != RunState.ACTIVE.name) return@withTransaction
            val days = ContentJson.parseProgramme(run.snapshotJson)?.days ?: Int.MAX_VALUE
            val day = ProgrammeRules.dayNumber(LocalDate.ofEpochDay(run.startDate), today()).coerceIn(0, days)
            dao.setState(runId, RunState.STOPPED.name, day)
        }
        changed()
    }

    /** Marks active runs past their last day as finished; returns only the ones changed by this call. */
    suspend fun finishDue(): List<Run> {
        val finished = finishDueInTransaction()
        if (finished.isNotEmpty()) changed()
        return finished
    }

    private suspend fun finishDueInTransaction(): List<Run> = db.withTransaction {
        val today = today()
        val due = dao.activeRuns().filter { r ->
            val days = ContentJson.parseProgramme(r.snapshotJson)?.days ?: return@filter false
            ProgrammeRules.dayNumber(LocalDate.ofEpochDay(r.startDate), today) > days
        }
        due.forEach { dao.setState(it.id, RunState.FINISHED.name, null) }
        due.mapNotNull { r ->
            toRun(r.copy(state = RunState.FINISHED.name), emptyList())?.let { run ->
                run.copy(days = loadDays(r.id))
            }
        }
    }

    suspend fun markFinishSeen(runId: String) = dao.markFinishSeen(runId)

    suspend fun setReminder(runId: String, time: LocalTime?) {
        dao.setReminder(runId, time?.let { it.hour * 60 + it.minute })
        changed()
    }

    private suspend fun loadDays(runId: String): Map<Int, RunDay> =
        (1..MAX_DAYS).mapNotNull { dao.day(runId, it) }.associate { it.day to it.toRunDay() }

    private suspend fun onCurrentDay(runId: String, change: (ProgrammeDayEntity) -> ProgrammeDayEntity) {
        db.withTransaction {
            val run = dao.run(runId) ?: return@withTransaction
            if (run.state != RunState.ACTIVE.name) return@withTransaction
            val days = ContentJson.parseProgramme(run.snapshotJson)?.days ?: return@withTransaction
            val day = ProgrammeRules.dayNumber(LocalDate.ofEpochDay(run.startDate), today())
            if (day !in 1..days) return@withTransaction
            val current = dao.day(runId, day)
                ?: ProgrammeDayEntity(runId, day, run.startDate + day - 1, false, null, null)
            dao.upsertDay(change(current))
        }
    }

    private fun toRun(r: ProgrammeRunEntity, days: List<ProgrammeDayEntity>): Run? {
        val programme = ContentJson.parseProgramme(r.snapshotJson) ?: return null
        return Run(
            id = r.id,
            programme = programme,
            level = Level.values().firstOrNull { it.name == r.level } ?: Level.EASY,
            start = LocalDate.ofEpochDay(r.startDate),
            reminder = r.reminderMinutes?.let { LocalTime.of(it / 60, it % 60) },
            state = RunState.values().firstOrNull { it.name == r.state } ?: RunState.ACTIVE,
            stoppedDay = r.stoppedDay,
            finishSeen = r.finishSeen,
            days = days.associate { it.day to it.toRunDay() },
        )
    }

    private fun ProgrammeDayEntity.toRunDay() = RunDay(day, LocalDate.ofEpochDay(date), done, note, photo)

    private companion object {
        const val MAX_DAYS = 30
    }
}
