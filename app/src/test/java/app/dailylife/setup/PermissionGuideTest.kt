package app.dailylife.setup

import android.app.Application
import android.os.PowerManager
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
}
