package app.dailylife.programme

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.core.programme.Programme
import app.dailylife.ui.components.AppCard
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.areaOf

/** The "no reminder" value of [ReminderRow], in minutes since midnight. */
internal const val NO_REMINDER = -1

/**
 * The daily reminder: its time (tap to change) and a way to turn it off. Used when starting a programme and on the
 * programme page. [tag] names the time button; the turn-off link is "[tag]_off".
 */
@Composable
internal fun ReminderRow(programme: Programme, minutes: Int, onChange: (Int) -> Unit, tag: String = "start_reminder") {
    val context = LocalContext.current
    val area = programme.areaOf()
    val on = minutes != NO_REMINDER
    AppCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.start_reminder_title), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text(
                    stringResource(if (programme.nightly) R.string.start_reminder_sub_nightly else R.string.start_reminder_sub),
                    fontSize = 13.sp, color = InkSecondary,
                )
                if (on) {
                    Text(
                        stringResource(R.string.start_reminder_turn_off), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                        modifier = Modifier.tap({ onChange(NO_REMINDER) }, role = Role.Button).padding(top = 4.dp).testTag("${tag}_off"),
                    )
                }
            }
            val shape = RoundedCornerShape(percent = 50)
            Text(
                if (on) String.format(java.util.Locale.getDefault(), "%02d:%02d", minutes / 60, minutes % 60) else stringResource(R.string.start_reminder_off),
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = area.strong,
                modifier = Modifier.tap(
                    onClick = {
                        val h = if (on) minutes / 60 else programme.reminder?.hour ?: 20
                        val m = if (on) minutes % 60 else programme.reminder?.minute ?: 0
                        TimePickerDialog(context, { _, hh, mm -> onChange(hh * 60 + mm) }, h, m, true).show()
                    },
                    role = Role.Button, focusShape = shape,
                ).clip(shape).background(area.tint, shape).padding(horizontal = 16.dp, vertical = 10.dp).testTag(tag),
            )
        }
    }
}
