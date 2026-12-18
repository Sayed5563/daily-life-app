package app.dailylife.setup

import app.dailylife.ui.motion.buttonFeel
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.lock.isLockServiceEnabled
import app.dailylife.ui.nav.FeatherCheck
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.Dusk
import app.dailylife.ui.theme.Ground
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextPrimary
import app.dailylife.ui.theme.TextSecondary

private val Soft = androidx.compose.ui.graphics.Color(0xFFEEF2F5)

/** True when notifications can actually be shown: the permission (Android 13+) and the app's own switch. */
internal fun notificationsGranted(c: Context) =
    (
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) && NotificationManagerCompat.from(c).areNotificationsEnabled()

/** The system page with this app's notification switch. */
internal fun appNotificationSettingsIntent(c: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun batteryAllowed(c: Context) =
    c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true

/**
 * The three switches the app needs. Each row shows a tick once it is on, and is checked again every time the
 * user comes back from system settings. Both "Done" and "Do this later" call [onDone].
 */
@Composable
fun PermissionGuide(onDone: () -> Unit) {
    val context = LocalContext.current
    var reminders by remember { mutableStateOf(notificationsGranted(context)) }
    var lock by remember { mutableStateOf(isLockServiceEnabled(context)) }
    var battery by remember { mutableStateOf(batteryAllowed(context)) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reminders = notificationsGranted(context)
                lock = isLockServiceEnabled(context)
                battery = batteryAllowed(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        reminders = notificationsGranted(context)
        // After "Don't allow" twice (once on some phones) the dialog no longer appears: the only way left is the
        // app's notification page in system settings.
        val activity = context.findActivity()
        val canAskAgain = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        if (!reminders && !canAskAgain) context.startActivity(appNotificationSettingsIntent(context))
    }

    val appName = stringResource(R.string.app_name)
    val allDone = reminders && lock && battery

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PermissionCard(
            tag = "perm_reminders",
            number = 1,
            granted = reminders,
            title = stringResource(R.string.perm_reminders),
            subtitle = stringResource(R.string.perm_reminders_sub),
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                ActionButton(stringResource(R.string.perm_allow), "perm_reminders_action") {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        PermissionCard(
            tag = "perm_lock",
            number = 2,
            granted = lock,
            title = stringResource(R.string.perm_lock),
            subtitle = stringResource(R.string.perm_lock_sub),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Ground).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NumberedStep(1, stringResource(R.string.perm_lock_step1))
                NumberedStep(2, stringResource(R.string.perm_lock_step2, appName))
                NumberedStep(3, stringResource(R.string.perm_lock_step3))
                if (Build.VERSION.SDK_INT >= 33) {
                    // Phones refuse accessibility for apps installed from a file until this is allowed.
                    NumberedStep(4, stringResource(R.string.perm_lock_step4))
                }
                // A small picture of the switch to look for.
                Row(
                    Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Surface)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(appName, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    FakeSwitch()
                    Text(
                        stringResource(R.string.perm_this_one),
                        style = MaterialTheme.typography.labelSmall,
                        color = Dusk,
                    )
                }
            }
            ActionButton(stringResource(R.string.perm_open_settings), "perm_lock_action") {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (Build.VERSION.SDK_INT >= 33) {
                ActionButton(stringResource(R.string.perm_open_app_info), "perm_lock_app_info") {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
        PermissionCard(
            tag = "perm_battery",
            number = 3,
            granted = battery,
            title = stringResource(R.string.perm_battery),
            subtitle = stringResource(R.string.perm_battery_sub),
        ) {
            ActionButton(stringResource(R.string.perm_allow), "perm_battery_action") {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        // Samsung's "Never sleeping apps" is a separate list that Android cannot report on, so this stays visible.
        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface).padding(16.dp).testTag("perm_samsung"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.perm_samsung_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.perm_samsung_steps, appName), style = MaterialTheme.typography.bodyMedium)
                ActionButton(stringResource(R.string.perm_samsung_open), "perm_samsung_action") {
                    context.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (allDone) {
                val doneSource = remember { MutableInteractionSource() }
                Button(
                    onClick = onDone,
                    interactionSource = doneSource,
                    modifier = Modifier.buttonFeel(doneSource).fillMaxWidth().testTag("perm_done"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Slate, contentColor = Surface),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp),
                ) { Text(stringResource(R.string.perm_done), style = MaterialTheme.typography.titleMedium, color = Surface) }
            } else {
                Text(
                    stringResource(R.string.perm_later),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.tap(onDone).padding(12.dp).testTag("perm_later"),
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    tag: String,
    number: Int,
    granted: Boolean,
    title: String,
    subtitle: String,
    actions: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface)
            .testTag(tag),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(if (granted) Slate else Soft),
                    contentAlignment = Alignment.Center,
                ) {
                    if (granted) {
                        Icon(FeatherCheck, contentDescription = null, tint = Surface, modifier = Modifier.size(16.dp))
                    } else {
                        Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        if (granted) stringResource(R.string.perm_granted) else subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            if (!granted) actions()
        }
    }
}

@Composable
private fun NumberedStep(n: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(Slate), contentAlignment = Alignment.Center) {
            Text(n.toString(), style = MaterialTheme.typography.labelSmall, color = Surface)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun FakeSwitch() {
    Box(
        Modifier.size(width = 40.dp, height = 24.dp).clip(CircleShape).background(Slate).padding(2.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(Surface))
    }
}

@Composable
private fun ActionButton(label: String, tag: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier.buttonFeel(source).fillMaxWidth().testTag(tag),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Slate, contentColor = Surface),
        border = BorderStroke(0.dp, Border),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 14.dp),
    ) { Text(label, style = MaterialTheme.typography.titleMedium, color = Surface) }
}

