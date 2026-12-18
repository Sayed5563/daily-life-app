package app.dailylife.ui.nav

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.dailylife.R
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.Ground
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary

object Routes {
    const val TODAY = "today"
    const val GROW = "grow"
    const val ME = "me"
    const val READING = "reading"
    const val SETUP = "setup"
    const val SETTINGS_PRAYER = "settings/prayer"
    const val SETTINGS_DAYS = "settings/days"
    const val SETTINGS_LOCK = "settings/lock"
    const val SETTINGS_LANGUAGE = "settings/language"
    const val SETTINGS_HELP = "settings/help"
}

private class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val Tabs = listOf(
    Tab(Routes.TODAY, R.string.tab_today, FeatherCalendarCheck),
    Tab(Routes.GROW, R.string.tab_grow, FeatherSprout),
    Tab(Routes.ME, R.string.tab_me, FeatherUser),
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    Scaffold(
        containerColor = Ground,
        bottomBar = {
            BottomBar(current) { route ->
                nav.navigate(route) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.padding(padding)) {
            composable(Routes.TODAY) { Stub(R.string.tab_today, "stub_today") }
            composable(Routes.GROW) { Stub(R.string.tab_grow, "stub_grow") }
            composable(Routes.ME) { Stub(R.string.tab_me, "stub_me") }
        }
    }
}

@Composable
private fun Stub(@StringRes label: Int, tag: String) {
    Box(
        Modifier.fillMaxSize().statusBarsPadding().testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Surface)) {
        HorizontalDivider(color = Border)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            Tabs.forEach { tab ->
                val selected = current == tab.route
                Column(
                    Modifier
                        .semantics { role = Role.Tab; this.selected = selected }
                        .clickable { onSelect(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) TabSelected else Surface)
                            .padding(horizontal = 24.dp, vertical = 4.dp),
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = if (selected) Slate else TextSecondary)
                    }
                    Text(
                        stringResource(tab.label),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) TextPrimary else TextSecondary,
                    )
                }
            }
        }
    }
}
