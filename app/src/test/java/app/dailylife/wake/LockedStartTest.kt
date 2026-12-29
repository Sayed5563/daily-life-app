package app.dailylife.wake

import app.dailylife.TestBase
import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.alarm.SystemEventsReceiver
import app.dailylife.core.wake.WakeAlarm
import app.dailylife.core.wake.WakeExtras
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowMediaPlayer

/** Storage as it is after a restart until the first unlock: everything but the device-protected part refuses. */
private class LockedStorage(base: Context) : ContextWrapper(base) {
    private val open get() = (baseContext.getSystemService(UserManager::class.java)).isUserUnlocked
    private fun <T> guard(what: String, block: () -> T): T {
        check(open) { "$what is locked until the first unlock" }
        return block()
    }
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = guard("preferences $name") { super.getSharedPreferences(name, mode) }
    override fun getFilesDir(): File = guard("files") { super.getFilesDir() }
    override fun getCacheDir(): File = guard("cache") { super.getCacheDir() }
    override fun getNoBackupFilesDir(): File = guard("no-backup files") { super.getNoBackupFilesDir() }
    override fun getDir(name: String?, mode: Int): File = guard("dir $name") { super.getDir(name, mode) }
    override fun getDatabasePath(name: String?): File = guard("database $name") { super.getDatabasePath(name) }
    override fun openOrCreateDatabase(name: String?, mode: Int, factory: SQLiteDatabase.CursorFactory?, handler: DatabaseErrorHandler?): SQLiteDatabase =
        guard("database $name") { super.openOrCreateDatabase(name, mode, factory, handler) }
}

/** The app exactly as it ships, started by the phone before the first unlock. */
class LockedStartApp : TestBase() {
    override val rescheduleOnStart = true

    override fun attachBaseContext(base: Context) {
        shadowOf(base.getSystemService(UserManager::class.java)).setUserUnlocked(false)
        super.attachBaseContext(LockedStorage(base))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 35], application = LockedStartApp::class)
class LockedStartTest {
    private val app = ApplicationProvider.getApplicationContext<Application>() as LockedStartApp
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms

    /** The whole way of test 2 on the real start-up code: restart, not unlocked, own sound, screen, Stop. */
    @Test
    fun ringsWithTheUsersSoundWithNothingUnlocked() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(60_000, 0) }
        val sound = WakeSounds(app) { true }.add("sound".byteInputStream(), "Song")!!
        WakeStore(app).put(listOf(WakeAlarm(1, LocalTime.now(ZoneId.systemDefault()).plusMinutes(3), doneUntil = Instant.now(), extras = WakeExtras(sound = sound, fadeSeconds = 10))))

        SystemEventsReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        val armed = alarms.single { it.alarmClockInfo != null }
        // The phone's clock cannot be moved here, so the alarm is told it is due.
        WakeStore(app).put(WakeStore(app).all().map { it.copy(snoozedUntil = Instant.now()) })
        val wake = WakeAlarms(app, app.container.clock)
        shadowOf(armed.operation).savedIntent.let { assertEquals(WakeReceiver.ACTION_RING, it.action); wake.fire(it.getIntExtra(WakeReceiver.EXTRA_ID, 0)) }
        assertTrue(wake.isRinging)
        assertEquals(WakeService::class.java.name, shadowOf(app).nextStartedService.component?.className)

        val player = WakeService.player(app, wake.alarms.value.single().extras) as WakeSound
        player.start()
        assertEquals("the user's own sound", 0, player.fallbacks)
        shadowOf(Looper.getMainLooper()).idle()
        player.stop()

        val log = WakeLog.read(app).joinToString("\n")
        for (part in listOf("LOCKED since restart", "Phone told the app: restarted, not unlocked yet", "Alarms set:", "ALARM FIRED", "SOUND STARTED, choice 1")) {
            assertTrue("$part is in\n$log", part in log)
        }
        println(log)

        // The unlock finishes the start even if the phone does not announce it.
        shadowOf(app.getSystemService(UserManager::class.java)).setUserUnlocked(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(WakeLog.read(app).any { "First unlock" in it })
    }
}
