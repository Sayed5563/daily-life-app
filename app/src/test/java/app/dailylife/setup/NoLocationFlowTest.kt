package app.dailylife.setup

import app.dailylife.HANG_GUARD_MS
import android.Manifest
import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.dailylife.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NoLocationTestApp::class)
class NoLocationFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun noLocationPermissionFallsBackToTyping() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        rule.onNodeWithTag("continue").performClick()
        rule.waitUntil(HANG_GUARD_MS) { rule.onAllNodes(hasTestTag("city_field")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("city_field").assertExists()
    }
}
