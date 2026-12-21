package app.dailylife.data

import app.dailylife.core.limit.TimeLimitRecord
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.stats.ChallengeEntry
import app.dailylife.core.stats.LockOffEvent
import app.dailylife.core.stats.Logs
import app.dailylife.core.stats.PracticeEntry
import app.dailylife.core.stats.PrayerMark
import app.dailylife.core.stats.ReadingEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** [zone] decides which local day a lock-off event falls on when filtering by date range. */
class LogRepository(db: AppDatabase, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val dao = db.logDao()

    fun logs(from: LocalDate, to: LocalDate): Flow<Logs> {
        val f = from.toString()
        val t = to.toString()
        val fromMillis = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMillis = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val first = combine(dao.prayers(f, t), dao.limits(f, t), dao.reading(f, t)) { a, b, c -> Triple(a, b, c) }
        val second = combine(dao.challenges(f, t), dao.practice(f, t), dao.lockOff(fromMillis, toMillis)) { a, b, c ->
            Triple(a, b, c)
        }
        return combine(first, second) { (prayers, limits, reading), (challenges, practice, lockOff) ->
            Logs(
                prayers = prayers.map { PrayerMark(LocalDate.parse(it.date), PrayerSlot.valueOf(it.slot), it.onTime) },
                limits = limits.map {
                    LocalDate.parse(it.date) to TimeLimitRecord(
                        it.blockId, Instant.parse(it.startedAt), it.plannedMinutes, it.usedMinutes, it.overtimeMinutes,
                    )
                },
                reading = reading.map { ReadingEntry(LocalDate.parse(it.date), it.bookId, it.pages, it.minutes) },
                challenges = challenges.map {
                    ChallengeEntry(LocalDate.parse(it.date), it.ideaId, it.skillStepId, it.text, it.done, it.note)
                },
                practice = practice.map {
                    PracticeEntry(LocalDate.parse(it.date), it.skillId, it.stepId, it.minutes, it.note)
                },
                lockOff = lockOff.map { LockOffEvent(Instant.ofEpochMilli(it.atMillis)) },
            )
        }
    }

    suspend fun markPrayer(m: PrayerMark) =
        dao.insertPrayer(PrayerMarkEntity(m.date.toString(), m.slot.name, m.onTime))

    /** Takes a mark back (a tick undone on the home-screen widget). */
    suspend fun unmarkPrayer(date: LocalDate, slot: PrayerSlot) = dao.deletePrayer(date.toString(), slot.name)

    suspend fun addLimit(date: LocalDate, r: TimeLimitRecord) = dao.insertLimit(
        LimitRecordEntity(
            date = date.toString(), blockId = r.blockId, startedAt = r.startedAt.toString(),
            plannedMinutes = r.plannedMinutes, usedMinutes = r.usedMinutes, overtimeMinutes = r.overtimeMinutes,
        ),
    )

    suspend fun addReading(e: ReadingEntry) =
        dao.insertReading(ReadingEntity(date = e.date.toString(), bookId = e.bookId, pages = e.pages, minutes = e.minutes))

    /** One challenge per day: saving again for the same date replaces the earlier entry. */
    suspend fun saveChallenge(e: ChallengeEntry) = dao.insertChallenge(
        ChallengeEntity(
            date = e.date.toString(), ideaId = e.ideaId, skillStepId = e.skillStepId,
            text = e.text, done = e.done, note = e.note,
        ),
    )

    suspend fun addPractice(e: PracticeEntry) = dao.insertPractice(
        PracticeEntity(date = e.date.toString(), skillId = e.skillId, stepId = e.stepId, minutes = e.minutes, note = e.note),
    )

    suspend fun addLockOff(e: LockOffEvent) = dao.insertLockOff(LockOffEntity(atMillis = e.at.toEpochMilli()))
}
