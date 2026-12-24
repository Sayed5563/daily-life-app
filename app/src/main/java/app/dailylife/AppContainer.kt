package app.dailylife

import android.content.Context
import androidx.room.Room
import app.dailylife.alarm.AlarmScheduler
import app.dailylife.data.AppDatabase
import app.dailylife.grow.ChallengeSession
import app.dailylife.data.LibraryRepository
import app.dailylife.data.LogRepository
import app.dailylife.data.MIGRATION_1_2
import app.dailylife.data.MIGRATION_2_3
import app.dailylife.data.MIGRATION_3_4
import app.dailylife.data.MIGRATION_4_5
import app.dailylife.run.RunLive
import app.dailylife.run.RunRepository
import app.dailylife.learn.LearnRepository
import app.dailylife.learn.LearnLibrary
import app.dailylife.meals.MealRepository
import app.dailylife.programme.LibraryFetcher
import app.dailylife.programme.LibraryStore
import app.dailylife.programme.PhotoStore
import app.dailylife.programme.ProgrammeRepository
import app.dailylife.data.PlanRepository
import app.dailylife.data.SettingsStore
import app.dailylife.setup.AndroidLocationFinder
import app.dailylife.setup.AppEntry
import app.dailylife.setup.LocationFinder
import app.dailylife.setup.lockableApps
import app.dailylife.wake.WakeAlarms
import app.dailylife.wake.WakeSounds
import java.io.File
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.sync.Mutex

/** Manual dependency container; everything is created on first use. */
class AppContainer(
    context: Context,
    val clock: Clock = Clock.systemDefaultZone(),
    /** Seams for the setup wizard: tests pass fakes. */
    val locationFinder: LocationFinder = AndroidLocationFinder(context.applicationContext),
    val installedApps: () -> List<AppEntry> = { lockableApps(context.applicationContext.packageManager, context.packageName) },
) {
    private val appContext = context.applicationContext

    /** One re-plan of the alarms at a time, so an older one can never overwrite a newer one. */
    val planLock = Mutex()

    /** Refreshes of the live countdown can come from an alarm and the app at once; one at a time keeps the last one right. */
    val liveLock = Mutex()

    val db: AppDatabase by lazy { Room.databaseBuilder(appContext, AppDatabase::class.java, "daily-life.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build() }
    /** The alarm clock. Works before the first unlock, so it depends on nothing else in here. */
    val wake: WakeAlarms by lazy { WakeAlarms(appContext, clock) }
    val wakeSounds: WakeSounds by lazy { WakeSounds(appContext) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val plan: PlanRepository by lazy { PlanRepository(db) }
    val logs: LogRepository by lazy { LogRepository(db, clock.zone) }
    val library: LibraryRepository by lazy { LibraryRepository(db) }
    val programmes: ProgrammeRepository by lazy {
        ProgrammeRepository(db, clock) { UUID.randomUUID().toString() }
            // The repository knows nothing about alarms; every change re-plans them, reminders included.
            .also { repo -> repo.onChanged = { AlarmScheduler(appContext, this).rescheduleAll() } }
    }

    val meals: MealRepository by lazy { MealRepository(db, clock) }

    val runs: RunRepository by lazy { RunRepository(db, clock) }

    /** The run that is going on now, if any. */
    val live: RunLive by lazy { RunLive(File(appContext.filesDir, RunLive.FILE)) }

    val learn: LearnRepository by lazy { LearnRepository(db) }

    val photos: PhotoStore by lazy { PhotoStore(appContext.filesDir) }

    val programmeLibrary: LibraryStore by lazy { LibraryStore(appContext, LibraryFetcher::get, clock) }
    val learnLibrary: LearnLibrary by lazy { LearnLibrary(appContext, LibraryFetcher::get, clock) }

    /** The skip count and start time of today's challenge, shared by the Today and Grow tabs. */
    val challengeSession: ChallengeSession by lazy { ChallengeSession(clock) }
}
