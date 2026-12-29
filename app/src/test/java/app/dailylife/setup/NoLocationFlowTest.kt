package app.dailylife.setup

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import app.dailylife.MainActivity
import app.dailylife.activityRule
import app.dailylife.eventually
import app.dailylife.tap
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
    val rule = activityRule<MainActivity>()

    @Test
    fun noLocationPermissionFallsBackToTyping() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        rule.onNodeWithTag("continue").tap()
        rule.eventually { rule.onAllNodes(hasTestTag("city_field")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("city_field").assertExists()
    }
}
