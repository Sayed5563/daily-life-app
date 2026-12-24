package app.dailylife.me.settings

import androidx.compose.foundation.layout.statusBarsPadding
import app.dailylife.ui.motion.ScreenSkeleton
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import app.dailylife.ui.components.AppSwitch
import app.dailylife.ui.motion.SkeletonBlocks
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.theme.Area
import app.dailylife.me.MeViewModel
import app.dailylife.setup.AppRow
import app.dailylife.setup.TimeCard
import app.dailylife.ui.theme.CardShadowA
import app.dailylife.ui.theme.RowShapeA
import app.dailylife.ui.theme.floatingCard
import app.dailylife.ui.theme.ProgressTrack
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.OnHero
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Night lock: on/off, bedtime and wake time, and which apps lock (browsers are never offered). */
@Composable
fun LockSettingsScreen(vm: MeViewModel, onBack: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadAppsOnce() }
    val state by vm.ui.collectAsState()
    val u = state ?: return ScreenSkeleton(Modifier.statusBarsPadding())
    val lock = u.settings.lock
    // Inside the lock window nothing that weakens the lock can be changed (the view model refuses it too).
    val guarded = u.lockGuardedUntil != null
    SettingsPage(stringResource(R.string.me_row_lock), "lock_settings", onBack) {
        u.lockGuardedUntil?.let { wake ->
            Text(
                stringResource(R.string.ls_guarded, wake.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))),
                style = MaterialTheme.typography.bodyMedium, color = InkSecondary, modifier = Modifier.testTag("ls_guarded"),
            )
        }
        Card {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ls_enabled), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.ls_enabled_sub), style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
                AppSwitch(
                    checked = lock.enabled, onCheckedChange = vm::setLockEnabled, enabled = !(guarded && lock.enabled),
                    offTrack = Area.SLATE.tint, offBorder = Area.SLATE.tint, offThumb = OnHero,
                    modifier = Modifier.testTag("lock_enabled"),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeCard(Modifier.weight(1f), R.string.night_bedtime, lock.bedtime, dark = true, tag = "bedtime", enabled = !guarded, onPick = vm::setBedtime)
            TimeCard(Modifier.weight(1f), R.string.night_wake, lock.wake, dark = false, tag = "wake", enabled = !guarded, onPick = vm::setWake)
        }
        Text(stringResource(R.string.night_apps), style = MaterialTheme.typography.labelLarge, color = InkSecondary)
        LockableApps(vm, lock.lockedPackages, keepOn = guarded, onToggle = vm::toggleApp)
    }
}

/** The phone's apps, each with a switch: on for those in [chosen]. [keepOn]: none may be switched off now. */
@Composable
internal fun LockableApps(vm: MeViewModel, chosen: Set<String>, keepOn: Boolean = false, onToggle: (String, Boolean) -> Unit) {
    if (vm.appsLoading) {
        Column(Modifier.testTag("apps_loading"), verticalArrangement = Arrangement.spacedBy(12.dp)) { SkeletonBlocks(List(6) { 56.dp }) }
    } else if (vm.apps.isEmpty()) {
        Text(stringResource(R.string.night_no_apps), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
    } else {
        Column(Modifier.fillMaxWidth().floatingCard(RowShapeA, CardShadowA)) {
            vm.apps.forEachIndexed { i, app ->
                val on = app.pkg in chosen
                AppRow(app, on, enabled = !(keepOn && on)) { onToggle(app.pkg, it) }
                if (i < vm.apps.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(ProgressTrack))
            }
        }
    }
}
