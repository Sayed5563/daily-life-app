package app.dailylife.setup

import android.Manifest
import android.app.Activity
import android.app.Application
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h1200dp")
class PermissionGuideTest {
    @get:Rule
    val rule = createComposeRule()

    private fun grantBatteryExemption() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.getSystemService(PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
    }

    @Test
    fun samsungGuideStaysAfterBatteryExemptionIsGranted() {
        ShadowBuild.setManufacturer("samsung")
        grantBatteryExemption()
        rule.setContent { PermissionGuide(onDone = {}) }
        rule.onNodeWithTag("perm_samsung").assertExists()
        rule.onNodeWithTag("perm_samsung_action").assertExists()
    }

    @Test
    fun otherPhonesDoNotSeeSamsungGuide() {
        ShadowBuild.setManufacturer("google")
        rule.setContent { PermissionGuide(onDone = {}) }
        assertTrue(rule.onAllNodes(hasTestTag("perm_samsung")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun restrictedSettingsHelpShownOnAndroid13Plus() {
        rule.setContent { PermissionGuide(onDone = {}) }
        rule.onNodeWithTag("perm_lock_app_info").assertExists()
    }

    // R25: once the phone stops showing the permission dialog, Allow opens the app's notification settings.

    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    /** A registry that answers every permission request at once with "denied", as a phone does after "Don't allow". */
    private val denyingOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, false)
            }
        }
    }

    private fun showDenying(rationale: Boolean) {
        var activity: Activity? = null
        rule.setContent {
            activity = LocalContext.current as Activity
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides denyingOwner) { PermissionGuide(onDone = {}) }
        }
        rule.waitForIdle()
        shadowOf(activity!!.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS, rationale)
        shadowOf(app).clearNextStartedActivities()
        rule.onNodeWithTag("perm_reminders_action").performClick()
        rule.waitForIdle()
    }

    @Test
    fun permanentlyDeniedAllowOpensAppNotificationSettings() {
        showDenying(rationale = false)
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, started?.action)
        assertEquals(app.packageName, started.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    fun firstDenialDoesNotJumpToSettings() {
        showDenying(rationale = true)
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun notificationsSwitchedOffInSettingsCountAsOff() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).setNotificationsEnabled(false)
        rule.setContent { PermissionGuide(onDone = {}) }
        rule.onNodeWithTag("perm_reminders_action").assertExists()
    }
}
