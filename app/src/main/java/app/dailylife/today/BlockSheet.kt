package app.dailylife.today

import app.dailylife.ui.motion.rememberHaptic
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import app.dailylife.ui.components.IconCircle
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.area
import app.dailylife.ui.theme.cardTitle
import app.dailylife.ui.theme.icon
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.plan.Block

/** What you can do with one block: shown when its row is tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockSheet(
    block: Block,
    name: String,
    isDone: Boolean,
    onStartLimit: (Block) -> Unit,
    onStopLimit: () -> Unit,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = rememberHaptic()
    val area = block.kind.area()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconCircle(block.kind.icon(), area, 40.dp)
                Text(name, style = MaterialTheme.typography.cardTitle, color = Ink)
            }
            if (LocalActiveLimit.current?.blockId == block.id) {
                SheetButton(stringResource(R.string.sheet_stop_limit), "sheet_stop_limit", area, filled = true) {
                    onStopLimit()
                    onDismiss()
                }
            } else if (block.timeLimitMinutes != null) {
                SheetButton(stringResource(R.string.sheet_start_limit), "sheet_start_limit", area, filled = true) {
                    onStartLimit(block)
                    onDismiss()
                }
            }
            SheetButton(
                stringResource(if (isDone) R.string.sheet_mark_undone else R.string.sheet_mark_done), "sheet_toggle_done", area,
            ) { haptic.tick(); onToggleDone(); onDismiss() }
            SheetButton(stringResource(R.string.sheet_edit), "sheet_edit", area) { onEdit() }
            SheetButton(stringResource(R.string.sheet_remove), "sheet_remove", area) { onRemove(); onDismiss() }
        }
    }
}
