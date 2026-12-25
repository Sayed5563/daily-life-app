package app.dailylife.ui.nav

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.dailylife.DailyLifeApp
import app.dailylife.MainActivity
import app.dailylife.alarm.Notifications
import app.dailylife.today.TodayTestApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The button on the home screen does its work once: the list of recent apps brings the same request again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TodayTestApp::class)
class OpenedAgainTest {
    private fun asked(flags: Int): String? {
        val app = ApplicationProvider.getApplicationContext<DailyLifeApp>()
        val intent = Intent(app, MainActivity::class.java).putExtra(Notifications.EXTRA_ROUTE, Notifications.ROUTE_FOCUS_START).addFlags(flags)
        val opened = Robolectric.buildActivity(MainActivity::class.java, intent).create()
        // An activity that is left open would go on beside the tests after this one.
        return opened.get().requestForTest?.route.also { opened.destroy() }
    }

    @Test fun theButtonIsObeyed() = assertEquals(Notifications.ROUTE_FOCUS_START, asked(Intent.FLAG_ACTIVITY_NEW_TASK))

    @Test fun fromTheRecentAppsNothingStarts() =
        assertNull(asked(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
}
