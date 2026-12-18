package app.dailylife.me.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.DayTemplate
import app.dailylife.me.MeViewModel
import app.dailylife.me.templateName
import app.dailylife.today.AddBlockSheet
import app.dailylife.today.blockName
import app.dailylife.today.slotName
import app.dailylife.ui.nav.FeatherChevronRight
import app.dailylife.ui.nav.FeatherTrash
import app.dailylife.ui.theme.Border
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.Surface
import app.dailylife.ui.theme.TextDisabled
import app.dailylife.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** My days: which template each weekday uses, and the blocks inside each template. */
@Composable
fun DaysScreen(vm: MeViewModel, onBack: () -> Unit) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val template = editing?.let { DayTemplate.valueOf(it) }
    if (template != null) {
        BackHandler { editing = null }
        TemplateBlocks(vm, template) { editing = null }
    } else {
        WeekPicker(vm, onBack) { editing = it.name }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekPicker(vm: MeViewModel, onBack: () -> Unit, onEdit: (DayTemplate) -> Unit) {
    val state by vm.ui.collectAsState()
    val u = state ?: return
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    SettingsPage(stringResource(R.string.me_row_days), "days_settings", onBack) {
        Text(stringResource(R.string.days_sub), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        DayOfWeek.entries.forEach { day ->
            val chosen = u.settings.week[day]
            Card {
                Text(day.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayTemplate.entries.forEach { t ->
                        FilterChip(
                            selected = chosen == t,
                            onClick = { vm.setDayTemplate(day, t) },
                            label = { Text(templateName(t)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Slate, selectedLabelColor = Surface),
                            modifier = Modifier.testTag("day_${day.name}_${t.name}"),
                        )
                    }
                }
            }
        }
        Text(stringResource(R.string.days_edit_title), style = MaterialTheme.typography.titleMedium)
        val shape = RoundedCornerShape(16.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(Surface).border(1.dp, Border, shape)) {
            DayTemplate.entries.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().clickable { onEdit(t) }.padding(16.dp).testTag("template_${t.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(templateName(t), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(FeatherChevronRight, contentDescription = null, tint = TextDisabled, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TemplateBlocks(vm: MeViewModel, t: DayTemplate, onBack: () -> Unit) {
    val all by vm.templates.collectAsState()
    val blocks = all[t].orEmpty()
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val editBlock = blocks.firstOrNull { it.id == editingId }

    SettingsPage(templateName(t), "template_blocks", onBack) {
        if (blocks.isEmpty()) {
            Text(stringResource(R.string.days_empty_blocks), style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.testTag("blocks_empty"))
        }
        blocks.forEach { b -> BlockRow(b, onEdit = { editingId = b.id }, onDelete = { vm.deleteBlock(t, b.id) }) }
        PillButton(stringResource(R.string.today_add_block), "add_template_block", Modifier.fillMaxWidth()) { adding = true }
    }
    if (adding) AddBlockSheet(
        initial = null, everyLabel = "", showScope = false,
        onSave = { block, _ -> vm.saveBlock(t, block) }, onDismiss = { adding = false },
    )
    if (editBlock != null) AddBlockSheet(
        initial = editBlock, everyLabel = "",
        onSave = { block, _ -> vm.saveBlock(t, block) }, onDismiss = { editingId = null },
    )
}

@Composable
private fun BlockRow(b: Block, onEdit: () -> Unit, onDelete: () -> Unit) {
    val when_ = when (val a = b.anchor) {
        is Anchor.Clock -> a.time.toString()
        is Anchor.AfterPrayer -> stringResource(R.string.days_after_prayer, a.minutes, slotName(a.slot))
    }
    Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).clickable(onClick = onEdit).testTag("block_${b.id}")) {
                Text(blockName(b), style = MaterialTheme.typography.titleMedium)
                Text(
                    "$when_ · " + stringResource(R.string.today_minutes, b.durationMinutes),
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onDelete).testTag("delete_${b.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FeatherTrash, contentDescription = stringResource(R.string.days_delete), tint = TextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}
